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

    @Test
    fun `an error cracks only the text near it`() {
        repeat(50) { seed ->
            val cracks = growErrorCrack(1000.0, 5000.0, 20.0, Random(seed))
            val points = cracks.filter { !it.isBranch }.flatMap { it.points }
            assertTrue(points.all { it.x in 860.0..1140.0 && abs(it.y) <= 10 })
            assertTrue(cracks.maxOf { it.reachedAt.last() } < 0.3)
        }
    }

    @Test
    fun `an error outside the text still cracks its end`() {
        assertTrue(growErrorCrack(300.0, 200.0, 20.0, Random(1)).flatMap { it.points }.isNotEmpty())
        assertEquals(emptyList<Crack>(), growErrorCrack(0.0, 0.0, 20.0, Random(1)))
    }

    @Test
    fun `gold fills a crack before it fades`() {
        val repair = Repair()
        assertEquals(0.0, repair.filled, 0.0)
        repair.age = 0.5
        assertEquals(1.0, repair.filled, 0.0)
        assertEquals(1.0, repair.opacity, 0.0)
        repair.age = 1.4
        assertEquals(0.0, repair.opacity, 0.0)
        assertTrue(repair.isOver)
    }
}
