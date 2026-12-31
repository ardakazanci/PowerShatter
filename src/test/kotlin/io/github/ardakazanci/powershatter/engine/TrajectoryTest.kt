package io.github.ardakazanci.powershatter.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt
import kotlin.random.Random

class TrajectoryTest {
    private val piece = cutGlass(8.0, 18.0, 4, Random(1)).first()
    private val reach = sqrt(piece.area) / 2

    private fun path(vararg ledges: Ledge) = planPath(
        Segment(0.0, x = 50.0, y = 10.0, velocityX = 20.0, velocityY = -30.0, gravity = 750.0, angle = 0.0, spin = 3.0),
        ledges.toList(), piece, lineHeight = 18.0, lifetime = 2.0, random = Random(2),
    )

    private fun lowest(path: List<Segment>) =
        (0..2000).maxOf { ms -> path.last { it.start <= ms / 1000.0 }.y(ms / 1000.0) }

    @Test
    fun `bounces and comes to rest on the text below`() {
        val path = path(Ledge(0.0, 500.0, 40.0))
        assertTrue(path.size > 2)
        assertTrue(path.last().isResting)
        assertEquals(40 - reach, lowest(path), 1e-6)
        for ((before, after) in path.zipWithNext()) {
            assertEquals(before.x(after.start), after.x(after.start), 1e-9)
            assertEquals(before.y(after.start), after.y(after.start), 1e-9)
        }
    }

    @Test
    fun `falls past text that ends before it`() {
        assertEquals(1, path(Ledge(0.0, 40.0, 40.0)).size)
        assertEquals(60 - reach, lowest(path(Ledge(0.0, 40.0, 40.0), Ledge(0.0, 500.0, 60.0))), 1e-6)
    }

    @Test
    fun `ignores text above it`() {
        assertEquals(1, path(Ledge(0.0, 500.0, 5.0)).size)
    }
}
