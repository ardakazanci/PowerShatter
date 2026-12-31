package io.github.ardakazanci.powershatter.render

import io.github.ardakazanci.powershatter.capture.CapturedGlyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.awt.Font
import kotlin.random.Random

class ShardSpritesTest {
    private fun glyph(text: String) =
        CapturedGlyph(text, 0.0, 0.0, 8.0, 18, 14, Font(Font.MONOSPACED, Font.PLAIN, 13), Color.ORANGE)

    @Test
    fun `uses three to six pieces`() {
        val sprites = ShardSprites(Random(1))
        repeat(100) { assertTrue(sprites.get(glyph("$it"), 1.0).size in 3..6) }
    }

    @Test
    fun `uses fewer pieces when asked`() {
        val sprites = ShardSprites(Random(1))
        repeat(20) { assertEquals(1, sprites.get(glyph("$it"), 1.0, maxPieces = 1).size) }
        repeat(50) { assertTrue(sprites.get(glyph("$it"), 1.0, maxPieces = 4).size in 3..4) }
    }

    @Test
    fun `draws at device resolution`() {
        fun pixels(scale: Double) = ShardSprites(Random(3)).get(glyph("W"), scale).sumOf { (_, s) -> s.image.width * s.image.height }
        assertTrue(pixels(2.0) > 2.5 * pixels(1.0))
    }

    @Test
    fun `only a very large deletion loses resolution`() {
        val sprites = ShardSprites(Random(1))
        assertEquals(2.0, sprites.scaleFor(List(150) { glyph("a") }, 2.0), 0.0)
        assertEquals(1.0, sprites.scaleFor(List(2000) { glyph("a") }, 2.0), 0.0)
        assertEquals(1.0, sprites.scaleFor(List(9000) { glyph("a") }, 1.0), 0.0)
    }

    @Test
    fun `cache has a size limit`() {
        val sprites = ShardSprites(Random(1))
        repeat(2000) { sprites.get(glyph("$it"), 1.0) }
        assertEquals(ShardSprites.MAX_CACHED, sprites.cachedCount)
    }
}
