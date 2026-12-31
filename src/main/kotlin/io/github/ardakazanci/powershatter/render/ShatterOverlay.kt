package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.Disposable
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.markup.HighlighterLayer
import com.intellij.openapi.editor.markup.HighlighterTargetArea
import com.intellij.openapi.editor.markup.RangeHighlighter
import com.intellij.openapi.editor.markup.TextAttributes
import com.intellij.ui.scale.JBUIScale
import com.intellij.util.ui.TimerUtil
import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.capture.Deletion
import io.github.ardakazanci.powershatter.capture.Restoration
import io.github.ardakazanci.powershatter.capture.spread
import io.github.ardakazanci.powershatter.capture.textLedges
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.ShardSimulation
import io.github.ardakazanci.powershatter.engine.Tile
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.geom.AffineTransform
import java.awt.geom.Line2D
import java.awt.geom.Rectangle2D
import javax.swing.JComponent

/**
 * A transparent layer on top of the editor's content. It scrolls with the code, ignores the mouse,
 * and repaints only the area around the pieces.
 */
class ShatterOverlay(private val editor: Editor, private val sprites: ShardSprites) : JComponent(), Disposable {
    internal val simulation = ShardSimulation<ShardSprite>()
    private val layer = ShardLayer()
    private val timer = TimerUtil.createNamedTimer("Power Shatter", FRAME_MILLIS) { onFrame() }
    private var lastFrame = 0L

    /** Hides restored text while its pieces fly back. Every way out of the animation has to clear it. */
    internal val hidden = ArrayList<RangeHighlighter>()

    private val resizeListener = object : ComponentAdapter() {
        override fun componentResized(e: ComponentEvent) = fitToContent()
    }

    val isAnimating: Boolean get() = timer.isRunning

    init {
        isOpaque = false
        isFocusable = false
        editor.contentComponent.add(this, 0)
        editor.contentComponent.addComponentListener(resizeListener)
        fitToContent()
    }

    /** Breaks everything that one action deleted. The pieces are shared out between all characters. */
    fun shatter(deletions: List<Deletion>, look: Look = Look()) {
        val count = deletions.sumOf { it.glyphs.size }
        val budget = simulation.budget
        if (count == 0 || budget == 0 || editor.document.isInBulkUpdate) return
        val piecesEach = (budget / count).coerceAtLeast(1)
        val displayScale = JBUIScale.sysScale(editor.contentComponent).toDouble()
        val scale = sprites.scaleFor(deletions.flatMap { it.glyphs }, displayScale)
        val visible = editor.scrollingModel.visibleAreaOnScrollingFinished

        val lineHeight = editor.lineHeight.toDouble()
        val shifts = deletions.map { shiftIntoView(it, visible) }

        val large = deletions.zip(shifts).filter { (deletion, _) ->
            deletion.kind.isLarge && deletion.glyphs.isNotEmpty() && !look.isReducedMotion
        }
        val ledges = if (large.isEmpty()) emptyList() else textLedges(
            editor, visible,
            top = large.minOf { (deletion, shift) -> deletion.glyphs.minOf { it.y } + shift.y },
            bottom = large.maxOf { (deletion, shift) -> deletion.glyphs.maxOf { it.y } + shift.y } + lineHeight * MAX_FALL,
        )

        var seen = 0
        for ((deletion, shift) in deletions.zip(shifts)) {
            // With more characters than pieces, leave some out evenly across all carets.
            val before = seen
            seen += deletion.glyphs.size
            val share = if (count <= budget) deletion.glyphs.size else seen * budget / count - before * budget / count
            val kept = spread(deletion.glyphs, share)
            if (kept.isEmpty()) continue
            val maxPieces = minOf(piecesEach, look.intensity.maxPieces(deletion.kind))
            val tiles = kept.map { Tile(it.x + shift.x, it.y + shift.y, it.width, cut(it, scale, maxPieces, look)) }
            if (look.isReducedMotion) {
                simulation.fadeOut(tiles)
                continue
            }
            val origin = Vec(deletion.origin.x + shift.x, deletion.origin.y + shift.y)
            simulation.shatter(
                deletion.kind, origin, tiles, lineHeight, if (deletion.kind.isLarge) ledges else emptyList(), look.intensity,
            )
        }
        start(null)
    }

    /**
     * Flies pieces back to form restored text. The real text is hidden until they arrive, but it's in the
     * document the whole time.
     */
    fun assemble(restoration: Restoration, look: Look = Look()) {
        try {
            flyBack(restoration, look)
        } catch (e: Exception) {
            stop(e)
        }
    }

    private fun flyBack(restoration: Restoration, look: Look) {
        reveal()
        val before = shardBounds(simulation)
        val glyphs = spread(restoration.glyphs, simulation.budgetWhenEmpty)
        if (glyphs.isEmpty()) return
        val piecesEach = minOf(simulation.budgetWhenEmpty / glyphs.size, look.intensity.maxPieces(restoration.kind))
        val scale = sprites.scaleFor(glyphs, JBUIScale.sysScale(editor.contentComponent).toDouble())
        val tiles = glyphs.map { Tile(it.x, it.y, it.width, cut(it, scale, piecesEach, look)) }
        if (look.isReducedMotion) simulation.fadeIn(tiles)
        else simulation.assemble(restoration.kind, restoration.origin, tiles, editor.lineHeight.toDouble(), look.intensity)
        hide(glyphs)
        start(before)
    }

    private fun cut(glyph: CapturedGlyph, scale: Double, maxPieces: Int, look: Look) =
        if (look.isReducedMotion) sprites.whole(glyph, scale) else sprites.get(glyph, scale, maxPieces)

    /** Leaves a light mark around characters that were just typed. */
    fun mark(points: List<Vec>, look: Look = Look()) {
        for (point in points) simulation.mark(point, editor.lineHeight.toDouble(), look.intensity, look.isReducedMotion)
        start(null)
    }

    /** Ends a return early, because the text is about to change and its pieces would be out of place. */
    fun finishAssembly() {
        if (hidden.isEmpty()) return
        val before = shardBounds(simulation)
        reveal()
        simulation.clear()
        before?.let(::repaint)
    }

    private fun start(previous: Rectangle?) {
        if (simulation.isIdle) {
            reveal()
        } else if (!timer.isRunning) {
            lastFrame = System.nanoTime()
            timer.start()
        }
        repaintShards(previous)
    }

    private fun hide(glyphs: List<CapturedGlyph>) {
        for (range in joinRanges(glyphs)) {
            hidden += editor.markupModel.addRangeHighlighter(
                range.first, range.last + 1, HighlighterLayer.SELECTION + 1, INVISIBLE, HighlighterTargetArea.EXACT_RANGE,
            )
        }
    }

    private fun reveal() {
        hidden.forEach { if (it.isValid) it.dispose() }
        hidden.clear()
    }

    /**
     * Deleting a long selection can scroll the editor to another place. The pieces then stay where
     * they were on screen, because their old place in the file is no longer visible.
     */
    private fun shiftIntoView(deletion: Deletion, visible: Rectangle): Vec {
        val isVisible = deletion.glyphs.any { visible.intersects(it.x, it.y, it.width, it.lineHeight.toDouble()) }
        if (isVisible) return Vec(0.0, 0.0)
        return Vec((visible.x - deletion.area.x).toDouble(), (visible.y - deletion.area.y).toDouble())
    }

    /** Never the target of mouse events, so clicks and selection reach the editor. */
    override fun contains(x: Int, y: Int): Boolean = false

    override fun paintComponent(g: Graphics) {
        if (simulation.isIdle) return
        val g2 = g.create() as Graphics2D
        try {
            var area = shardBounds(simulation) ?: return
            g2.clipBounds?.let { area = area.intersection(it) }
            layer.paint(g2, simulation, editor.colorsScheme.defaultForeground, editor.lineHeight, area)
        } catch (e: Exception) {
            stop(e)
        } finally {
            g2.dispose()
        }
    }

    private fun onFrame() {
        try {
            val now = System.nanoTime()
            val before = shardBounds(simulation)
            // After a long stall, carry on from where the effect was instead of skipping it.
            simulation.advance(((now - lastFrame) / 1e9).coerceAtMost(MAX_FRAME_SECONDS))
            lastFrame = now
            if (!simulation.isAssembling) reveal()
            repaintShards(before)
            if (simulation.isIdle) {
                timer.stop()
                layer.release()
            }
        } catch (e: Exception) {
            stop(e)
        }
    }

    private fun repaintShards(previous: Rectangle?) {
        val current = shardBounds(simulation)
        val dirty = if (previous != null && current != null) previous.union(current) else previous ?: current
        dirty?.let(::repaint)
    }

    private fun stop(cause: Exception) {
        LOG.warn("Effect stopped", cause)
        reveal()
        timer.stop()
        simulation.clear()
        layer.release()
        repaint()
    }

    private fun fitToContent() = setBounds(0, 0, editor.contentComponent.width, editor.contentComponent.height)

    override fun dispose() {
        reveal()
        timer.stop()
        simulation.clear()
        layer.release()
        val content = editor.contentComponent
        content.removeComponentListener(resizeListener)
        content.remove(this)
        content.repaint()
    }

    private companion object {
        val LOG = logger<ShatterOverlay>()
        const val FRAME_MILLIS = 16
        const val MAX_FRAME_SECONDS = 0.05

        /** Pieces fade before they fall further than this, in line heights. */
        const val MAX_FALL = 11

        val INVISIBLE = TextAttributes(Color(0, 0, 0, 0), null, null, null, Font.PLAIN)
    }
}

/** Offsets that the glyphs cover. Neighbors are joined, also across a single blank. */
internal fun joinRanges(glyphs: List<CapturedGlyph>): List<IntRange> {
    val joined = ArrayList<IntRange>()
    for (glyph in glyphs.sortedBy { it.offset }) {
        val range = glyph.offset until glyph.offset + glyph.text.length
        val last = joined.lastOrNull()
        if (last != null && range.first - last.last <= 2) joined[joined.lastIndex] = last.first..range.last
        else joined += range
    }
    return joined
}

internal fun paintShards(g: Graphics2D, simulation: ShardSimulation<ShardSprite>) {
    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    val visible = g.clipBounds
    for (shard in simulation.shards) {
        val sprite = shard.content
        if (visible != null && !visible.intersects(boundsOf(shard.x, shard.y, sprite.radius))) continue
        val place = AffineTransform.getTranslateInstance(shard.x, shard.y)
        place.rotate(shard.angle)
        place.translate(-sprite.centerX, -sprite.centerY)
        place.scale(1 / sprite.scale, 1 / sprite.scale)
        g.composite = AlphaComposite.SrcOver.derive(shard.opacity.toFloat())
        g.drawImage(sprite.image, place, null)
    }
}

internal fun paintCracks(g: Graphics2D, simulation: ShardSimulation<*>, color: Color, lineHeight: Int) {
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    g.color = color
    val visible = g.clipBounds
    val line = Line2D.Double()
    val main = BasicStroke(lineHeight * 0.065f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER)
    val thin = BasicStroke(lineHeight * 0.04f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER)
    for (group in simulation.cracks) {
        g.composite = AlphaComposite.SrcOver.derive((group.opacity * CRACK_ALPHA).toFloat())
        for (crack in group.cracks) {
            g.stroke = if (crack.isBranch) thin else main
            // Smooth edges cost as much as the bounds of a shape, so draw a long crack in short parts.
            for ((from, to) in crack.visiblePoints(group.age).zipWithNext()) {
                line.setLine(from.x, from.y, to.x, to.y)
                if (visible == null || line.intersects(visible)) g.draw(line)
            }
        }
    }
}

private const val CRACK_ALPHA = 0.8

/** The area that all pieces and cracks cover, or null when there are none. */
internal fun shardBounds(simulation: ShardSimulation<ShardSprite>): Rectangle? {
    val pieces = simulation.shards.asSequence().map { boundsOf(it.x, it.y, it.content.radius) }
    val cracks = simulation.cracks.asSequence().flatMap { it.cracks }.flatMap { it.points }.map { boundsOf(it.x, it.y, 2.0) }
    return (pieces + cracks).reduceOrNull { a, b -> a.apply { add(b) } }?.bounds
}

private fun boundsOf(x: Double, y: Double, radius: Double) =
    // One extra pixel for smooth edges.
    Rectangle2D.Double(x - radius - 1, y - radius - 1, 2 * radius + 2, 2 * radius + 2)
