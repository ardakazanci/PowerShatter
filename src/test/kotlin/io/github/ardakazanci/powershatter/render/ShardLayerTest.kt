package io.github.ardakazanci.powershatter.render

import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import io.github.ardakazanci.powershatter.engine.ShardSimulation
import io.github.ardakazanci.powershatter.engine.ShatterKind
import io.github.ardakazanci.powershatter.engine.Tile
import io.github.ardakazanci.powershatter.engine.Vec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.random.Random

class ShardLayerTest {
    private val simulation = ShardSimulation<ShardSprite>(Random(1)).apply {
        val glyph = CapturedGlyph("W", 40.0, 20.0, 8.0, 18, 14, Font(Font.MONOSPACED, Font.PLAIN, 13), Color.ORANGE)
        val pieces = ShardSprites(Random(1)).get(glyph, 2.0)
        shatter(ShatterKind.LINE, Vec(44.0, 29.0), listOf(Tile(40.0, 20.0, 8.0, pieces)), 18.0)
        advance(0.2)
    }

    private fun draw(paint: (Graphics2D) -> Unit): BufferedImage {
        val image = BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB_PRE)
        val g = image.createGraphics()
        g.scale(2.0, 2.0)
        g.translate(3, 5)
        paint(g)
        g.dispose()
        return image
    }

    private fun pixels(image: BufferedImage) = image.getRGB(0, 0, 200, 200, null, 0, 200)

    @Test
    fun `looks the same as drawing straight to the screen`() {
        val direct = pixels(draw { paintShards(it, simulation); paintCracks(it, simulation, Color.WHITE, 18) })
        val layer = ShardLayer()
        val layered = pixels(draw { layer.paint(it, simulation, Color.WHITE, 18, shardBounds(simulation)!!) })
        assertTrue(direct.any { it != 0 })
        assertTrue(direct.zip(layered.toList()).all { (a, b) -> abs((a ushr 24) - (b ushr 24)) <= 2 })
    }

    @Test
    fun `leaves nothing from the previous frame`() {
        val layer = ShardLayer()
        val area = Rectangle(0, 0, 90, 90)
        draw { layer.paint(it, simulation, Color.WHITE, 18, area) }
        val empty = draw { layer.paint(it, ShardSimulation(), Color.WHITE, 18, area) }
        assertEquals(0, pixels(empty).count { it != 0 })
    }
}
