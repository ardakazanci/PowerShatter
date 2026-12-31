package io.github.ardakazanci.powershatter.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CrackTest {
    private val cracks = growCracks(
        Vec(60.0, 9.0), listOf(Row(0.0, 200.0, 9.0)), lineHeight = 18.0, reach = { abs(it.x - 60) / 1000 }, random = Random(3),
    ).filter { !it.isBranch }

    @Test
    fun `spreads from the caret to both ends`() {
        assertEquals(listOf(0.0, 200.0), cracks.map { it.points.last().x })
        assertTrue(cracks.all { it.points.first().x == 60.0 })
    }

    @Test
    fun `a tall block costs no more than a short one`() {
        fun points(rows: Int) = growCracks(
            Vec(300.0, 9.0), List(rows) { Row(0.0, 600.0, 9 + it * 18.0) }, 18.0, { 0.0 }, Random(3),
        )
        val tall = points(60)
        assertTrue(tall.size in 5..14)
        assertTrue(tall.flatMap { it.points }.all { it.x in 0.0..600.0 && it.y in 0.0..60 * 18.0 })
    }

    @Test
    fun `grows with time`() {
        val right = cracks.last()
        assertTrue(right.visiblePoints(0.0).isEmpty())
        val half = right.visiblePoints(0.07).last().x
        assertEquals(130.0, half, 1.0)
        assertEquals(right.points, right.visiblePoints(1.0))
    }
}
