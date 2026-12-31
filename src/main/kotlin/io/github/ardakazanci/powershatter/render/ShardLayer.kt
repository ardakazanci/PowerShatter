package io.github.ardakazanci.powershatter.render

import io.github.ardakazanci.powershatter.engine.ShardSimulation
import java.awt.AlphaComposite
import java.awt.Color
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import kotlin.math.max

/**
 * Draws all pieces into one image in memory, then copies it to the screen. On a GPU every separate image
 * has a fixed cost, so hundreds of small pieces are much slower to draw there one by one.
 */
internal class ShardLayer {
    private var image: BufferedImage? = null

    /** Draws the part inside [area], which is in the coordinates of [g]. */
    fun paint(g: Graphics2D, simulation: ShardSimulation<ShardSprite>, crackColor: Color, lineHeight: Int, area: Rectangle) {
        if (area.isEmpty) return
        val toDevice = g.transform
        // Work in whole device pixels, so the copy doesn't blur anything.
        val device = toDevice.createTransformedShape(area).bounds
        val isHuge = device.width.toLong() * device.height > MAX_SHARP_PIXELS
        val reduction = if (isHuge && toDevice.scaleX >= 2) 2 else 1
        val width = (device.width + reduction - 1) / reduction
        val height = (device.height + reduction - 1) / reduction
        val target = imageOfSize(width, height)

        val layer = target.createGraphics()
        try {
            layer.clipRect(0, 0, width, height)
            layer.composite = AlphaComposite.Clear
            layer.fillRect(0, 0, width, height)
            layer.composite = AlphaComposite.SrcOver
            layer.transform = AffineTransform.getScaleInstance(1.0 / reduction, 1.0 / reduction).apply {
                translate(-device.x.toDouble(), -device.y.toDouble())
                concatenate(toDevice)
            }
            paintShards(layer, simulation)
            paintCracks(layer, simulation, crackColor, lineHeight)
        } finally {
            layer.dispose()
        }

        g.transform = AffineTransform()
        // Smooth scaling of an image that isn't in video memory takes tens of milliseconds.
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR)
        g.drawImage(
            target,
            device.x, device.y, device.x + width * reduction, device.y + height * reduction,
            0, 0, width, height, null,
        )
        g.transform = toDevice
    }

    /** Frees the memory. The image is created again when it's needed. */
    fun release() {
        image?.flush()
        image = null
    }

    private fun imageOfSize(width: Int, height: Int): BufferedImage {
        image?.takeIf { it.width >= width && it.height >= height }?.let { return it }
        val grown = BufferedImage(
            max(width, image?.width ?: 0), max(height, image?.height ?: 0), BufferedImage.TYPE_INT_ARGB_PRE,
        )
        // It changes on every frame, so a copy in video memory would never be reused.
        grown.accelerationPriority = 0f
        release()
        image = grown
        return grown
    }

    private companion object {
        /** Above this, use half the resolution of a HiDPI display. It takes most of a large window to get there. */
        const val MAX_SHARP_PIXELS = 2_500_000L
    }
}
