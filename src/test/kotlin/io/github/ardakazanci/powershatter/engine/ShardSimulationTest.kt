package io.github.ardakazanci.powershatter.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShardSimulationTest {
    private val pieces = cutGlass(8.0, 18.0, 6, Random(1)).map { it to Unit }

    private fun simulation() = ShardSimulation<Unit>(Random(7)).apply { shatter(100.0, 50.0, 8.0, 18.0, pieces) }

    @Test
    fun `path does not depend on the frame rate`() {
        val slow = simulation().apply { advance(0.2) }
        val fast = simulation().apply { repeat(200) { advance(0.001) } }

        assertEquals(slow.shards.size, fast.shards.size)
        for ((a, b) in slow.shards.zip(fast.shards)) {
            assertEquals(a.x, b.x, 1e-6)
            assertEquals(a.y, b.y, 1e-6)
            assertEquals(a.angle, b.angle, 1e-6)
            assertEquals(a.opacity, b.opacity, 1e-6)
        }
    }

    @Test
    fun `starts whole and opaque, then falls`() {
        val simulation = simulation()
        for ((shard, piece) in simulation.shards.zip(pieces)) {
            assertEquals(100 + piece.first.center.x, shard.x, 1e-9)
            assertEquals(50 + piece.first.center.y, shard.y, 1e-9)
            assertEquals(1.0, shard.opacity, 0.0)
        }
        val before = simulation.shards.map { it.y }.average()
        simulation.advance(0.25)
        assertTrue(simulation.shards.map { it.y }.average() > before + 9)
    }

    @Test
    fun `becomes idle when every piece has faded`() {
        val simulation = simulation()
        simulation.advance(ShardSimulation.MIN_LIFETIME - 0.01)
        assertFalse(simulation.isIdle)
        simulation.advance(ShardSimulation.MAX_LIFETIME)
        assertTrue(simulation.isIdle)
    }

    @Test
    fun `never exceeds the piece limit`() {
        val simulation = ShardSimulation<Unit>(Random(1))
        repeat(500) { simulation.shatter(0.0, 0.0, 8.0, 18.0, pieces) }
        assertEquals(ShardSimulation.MAX_SHARDS, simulation.shards.size)
    }
}
