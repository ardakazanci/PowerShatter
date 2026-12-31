package io.github.ardakazanci.powershatter.render

import io.github.ardakazanci.powershatter.engine.Vec
import java.awt.AlphaComposite
import java.awt.Color
import java.awt.Graphics2D
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import kotlin.math.ceil

/** Everything that changes how a grown crack looks. [pixels] is the number of display pixels per unit. */
internal data class CrackStyle(
    val opacity: Double, val zoomX: Double, val zoomY: Double, val pixels: Double, val lineHeight: Int, val color: Color,
)

/**
 * A grown crack, drawn once. It can stay on screen for hours, and smooth lines are too slow to draw again
 * for every crack each time the editor scrolls.
 */
internal class CrackPicture(crack: ErrorCracks.ErrorCrack, val style: CrackStyle) {
    private val margin = style.lineHeight / 2
    private val image = BufferedImage(
        ceil((crack.width * style.zoomX + 2 * margin) * style.pixels).toInt(),
        ceil(style.lineHeight * style.pixels).toInt(),
        BufferedImage.TYPE_INT_ARGB_PRE,
    )

    init {
        val g = image.createGraphics()
        try {
            g.scale(style.pixels, style.pixels)
            CrackPainter(g, style.lineHeight, style.color) {
                Vec(margin + it.x * style.zoomX, style.lineHeight / 2.0 + it.y * style.zoomY)
            }.paintGlass(crack, Double.MAX_VALUE, style.opacity)
        } finally {
            g.dispose()
        }
    }

    /** Draws the crack with the start of its line at [origin]. */
    fun paint(g: Graphics2D, origin: Vec, opacity: Double) {
        if (opacity <= 0) return
        val place = AffineTransform.getTranslateInstance(origin.x - margin, origin.y - style.lineHeight / 2.0)
        place.scale(1 / style.pixels, 1 / style.pixels)
        g.composite = AlphaComposite.SrcOver.derive(opacity.toFloat())
        g.drawImage(image, place, null)
    }
}
