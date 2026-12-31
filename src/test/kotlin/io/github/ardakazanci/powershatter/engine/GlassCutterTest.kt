package io.github.ardakazanci.powershatter.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GlassCutterTest {
    @Test
    fun `pieces cover the whole pane`() {
        repeat(500) { seed ->
            val count = 3 + seed % 4
            val pieces = cutGlass(8.0, 18.0, count, Random(seed))

            assertEquals(count, pieces.size)
            assertEquals(8.0 * 18.0, pieces.sumOf { it.area }, 1e-6)
            for (piece in pieces) {
                assertTrue("seed $seed has a sliver", piece.area > 1)
                assertTrue(piece.center.x in 0.0..8.0 && piece.center.y in 0.0..18.0)
                assertTrue(piece.outline.all { it.x in -1e-9..8.000001 && it.y in -1e-9..18.000001 })
            }
        }
    }

    @Test
    fun `same seed gives the same cut`() {
        fun cut(seed: Int) = cutGlass(8.0, 18.0, 5, Random(seed)).map { it.outline }
        assertEquals(cut(1), cut(1))
        assertTrue(cut(1) != cut(2))
    }
}
