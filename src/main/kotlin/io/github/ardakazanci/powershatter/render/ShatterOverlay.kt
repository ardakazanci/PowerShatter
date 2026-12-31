package io.github.ardakazanci.powershatter.render

import com.intellij.openapi.Disposable
import com.intellij.openapi.diagnostic.logger
import com.intellij.openapi.editor.Editor
import com.intellij.ui.scale.JBUIScale
import com.intellij.util.ui.TimerUtil
import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.engine.ShardSimulation
import java.awt.AlphaComposite
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.geom.AffineTransform
import java.awt.geom.Rectangle2D
import javax.swing.JComponent

/**
 * A transparent layer on top of the editor's content. It scrolls with the code, ignores the mouse,
 * and repaints only the area around the pieces.
 */
class ShatterOverlay(private val editor: Editor, private val sprites: ShardSprites) : JComponent(), Disposable {
    private val simulation = ShardSimulation<ShardSprite>()
    private val timer = TimerUtil.createNamedTimer("Power Shatter", FRAME_MILLIS) { onFrame() }
    private var lastFrame = 0L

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

    fun shatter(glyph: CapturedGlyph) {
        val scale = JBUIScale.sysScale(editor.contentComponent).toDouble()
        simulation.shatter(glyph.x, glyph.y, glyph.width, glyph.lineHeight.toDouble(), sprites.get(glyph, scale))
        if (simulation.isIdle) return
        if (!timer.isRunning) {
            lastFrame = System.nanoTime()
            timer.start()
        }
        repaintShards(null)
    }

    /** Never the target of mouse events, so clicks and selection reach the editor. */
    override fun contains(x: Int, y: Int): Boolean = false

    override fun paintComponent(g: Graphics) {
        if (simulation.isIdle) return
        val g2 = g.create() as Graphics2D
        try {
            paintShards(g2, simulation)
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
            simulation.advance((now - lastFrame) / 1e9)
            lastFrame = now
            repaintShards(before)
            if (simulation.isIdle) timer.stop()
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
        timer.stop()
        simulation.clear()
        repaint()
    }

    private fun fitToContent() = setBounds(0, 0, editor.contentComponent.width, editor.contentComponent.height)

    override fun dispose() {
        timer.stop()
        simulation.clear()
        val content = editor.contentComponent
        content.removeComponentListener(resizeListener)
        content.remove(this)
        content.repaint()
    }

    private companion object {
        val LOG = logger<ShatterOverlay>()
        const val FRAME_MILLIS = 16
    }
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

/** The area that all pieces cover, or null when there are none. */
internal fun shardBounds(simulation: ShardSimulation<ShardSprite>): Rectangle? =
    simulation.shards
        .map { boundsOf(it.x, it.y, it.content.radius) }
        .reduceOrNull { a, b -> a.createUnion(b) as Rectangle2D.Double }
        ?.bounds

private fun boundsOf(x: Double, y: Double, radius: Double) =
    // One extra pixel for smooth edges.
    Rectangle2D.Double(x - radius - 1, y - radius - 1, 2 * radius + 2, 2 * radius + 2)
