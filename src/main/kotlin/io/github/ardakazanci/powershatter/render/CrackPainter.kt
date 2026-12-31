package io.github.ardakazanci.powershatter.render

import io.github.ardakazanci.powershatter.engine.Crack
import io.github.ardakazanci.powershatter.engine.Look
import io.github.ardakazanci.powershatter.engine.Repair
import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D

/** Draws the crack of one line, and the gold that fills it. [place] gives the position of a point of its shape. */
internal class CrackPainter(
    private val g: Graphics2D, lineHeight: Int, private val color: Color, private val place: (Vec) -> Vec,
) {
    private val unit = lineHeight.toFloat()

    init {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    }

    fun paintGlass(crack: ErrorCracks.ErrorCrack, look: Look) {
        val fadeIn = if (look.isReducedMotion) (crack.age / crack.grownAt).coerceIn(0.0, 1.0) else 1.0
        val shown = if (look.isReducedMotion) Double.MAX_VALUE else crack.age
        paintGlass(crack, shown, look.intensity.mark * fadeIn * (1 - (crack.repair?.filled ?: 0.0)))
    }

    fun paintGlass(crack: ErrorCracks.ErrorCrack, shown: Double, opacity: Double) {
        val (branches, main) = visibleLines(crack, shown)
        // A light edge next to the dark line makes it look like glass instead of a stroke through the text.
        for ((lines, width) in listOf(main to 0.04f, branches to 0.03f)) stroke(lines, EDGE, width, opacity * 0.6, down = 0.05)
        for ((lines, width) in listOf(main to 0.055f, branches to 0.035f)) stroke(lines, color, width, opacity)
    }

    fun paintGold(crack: ErrorCracks.ErrorCrack, repair: Repair, look: Look, isDark: Boolean, isPlain: Boolean) {
        val opacity = if (look.isReducedMotion) repair.stillOpacity else repair.opacity
        val shown = if (look.isReducedMotion) Double.MAX_VALUE else repair.filled * (crack.grownAt + 1e-3)
        val (branches, main) = visibleLines(crack, shown)
        val gold = if (isDark) GOLD_ON_DARK else GOLD_ON_LIGHT
        if (!isPlain) stroke(main, GLOW, 0.26f, opacity * 0.18)
        for ((lines, width) in listOf(main to 0.08f, branches to 0.05f)) stroke(lines, gold, width, opacity * 0.85)
        if (isPlain) return
        stroke(main, SHINE, 0.02f, opacity * 0.7, down = -0.02)
        if (look.isReducedMotion || repair.filled >= 1) return
        // A bright drop at the front of the gold while it runs.
        for (points in main) {
            for ((size, alpha) in listOf(0.24 to 0.35, 0.11 to 0.95)) {
                g.composite = AlphaComposite.SrcOver.derive(alpha.toFloat())
                g.color = SHINE
                val radius = unit * size
                g.fill(Ellipse2D.Double(points.last().x - radius, points.last().y - radius, 2 * radius, 2 * radius))
            }
        }
    }

    /** What's visible of the branches, and of the lines they grow from. */
    private fun visibleLines(crack: ErrorCracks.ErrorCrack, shown: Double): Pair<List<List<Vec>>, List<List<Vec>>> {
        val (branches, main) = crack.shape.partition { it.isBranch }
        fun visible(lines: List<Crack>) = lines.map { it.visiblePoints(shown).map(place) }.filter { it.size > 1 }
        return visible(branches) to visible(main)
    }

    /** Draws all [lines] as one shape, which is faster and keeps places where they meet from getting darker. */
    private fun stroke(lines: List<List<Vec>>, color: Color, width: Float, opacity: Double, down: Double = 0.0) {
        if (lines.isEmpty() || opacity <= 0) return
        val path = Path2D.Double()
        for (points in lines) {
            path.moveTo(points[0].x, points[0].y + unit * down)
            for (i in 1 until points.size) path.lineTo(points[i].x, points[i].y + unit * down)
        }
        g.composite = AlphaComposite.SrcOver.derive(opacity.coerceAtMost(1.0).toFloat())
        g.color = color
        g.stroke = BasicStroke(unit * width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.draw(path)
    }

    private companion object {
        val EDGE: Color = Color.WHITE
        val GLOW = Color(0xFFC53D)
        val SHINE = Color(0xFFF1B8)
        val GOLD_ON_LIGHT = Color(0xD19A1C)
        val GOLD_ON_DARK = Color(0xE5B034)
    }
}
