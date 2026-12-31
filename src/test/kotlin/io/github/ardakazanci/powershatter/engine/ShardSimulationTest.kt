package io.github.ardakazanci.powershatter.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot
import kotlin.random.Random

class ShardSimulationTest {
    private val pieces = cutGlass(WIDTH, HEIGHT, 6, Random(1)).map { it to Unit }

    /** A line of ten characters, or a single one. */
    private fun simulation(kind: ShatterKind, ledges: List<Ledge> = emptyList()): ShardSimulation<Unit> {
        val tiles = List(if (kind.isLarge) 10 else 1) { Tile(100 + it * WIDTH, 50.0, WIDTH, pieces) }
        return ShardSimulation<Unit>(Random(7)).apply { shatter(kind, Vec(100.0, 59.0), tiles, HEIGHT, ledges) }
    }

    @Test
    fun `path does not depend on the frame rate`() {
        val floor = listOf(Ledge(0.0, 1000.0, 50 + 1.3 * HEIGHT))
        val slow = simulation(ShatterKind.LINE, floor).apply { advance(0.5) }
        val fast = simulation(ShatterKind.LINE, floor).apply { repeat(500) { advance(0.001) } }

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
        val simulation = simulation(ShatterKind.CHARACTER)
        for ((shard, piece) in simulation.shards.zip(pieces)) {
            assertEquals(100 + piece.first.center.x, shard.x, 1e-9)
            assertEquals(50 + piece.first.center.y, shard.y, 1e-9)
            assertEquals(1.0, shard.opacity, 0.0)
        }
        assertTrue(simulation.cracks.isEmpty())
        val before = simulation.shards.map { it.y }.average()
        simulation.advance(0.25)
        assertTrue(simulation.shards.map { it.y }.average() > before + 9)
    }

    @Test
    fun `characters break in order as the crack reaches them`() {
        val simulation = simulation(ShatterKind.SELECTION)
        val start = simulation.shards.map { it.x to it.y }
        simulation.advance(0.05)
        val moved = simulation.shards.zip(start).map { (shard, from) -> (shard.x to shard.y) != from }
        assertTrue(moved.first())
        assertFalse(moved.last())
        assertEquals(moved.sortedDescending(), moved)
    }

    @Test
    fun `a line freezes after it cracks, then breaks`() {
        val simulation = simulation(ShatterKind.LINE)
        fun positions() = simulation.shards.map { it.x to it.y }
        val spread = 10 * WIDTH / (HEIGHT * 50)
        simulation.advance(spread + 0.021)
        val frozen = positions()
        simulation.advance(0.045)
        assertEquals(frozen, positions())
        simulation.advance(0.02)
        assertTrue(frozen.zip(positions()).all { (a, b) -> a != b })
    }

    @Test
    fun `becomes idle in time`() {
        val longest = mapOf(ShatterKind.CHARACTER to 0.38, ShatterKind.LINE to 0.9)
        for (kind in ShatterKind.entries) {
            val simulation = simulation(kind)
            simulation.advance(kind.minLifetime - 0.01)
            assertFalse(simulation.isIdle)
            simulation.advance((longest[kind] ?: 0.7) - kind.minLifetime + 0.01)
            assertTrue("$kind", simulation.isIdle)
        }
        val line = ShatterKind.LINE
        assertTrue(line.maxSpread + 0.02 + line.hitStop + line.maxLifetime <= 0.9)
    }

    private fun returning(kind: ShatterKind): ShardSimulation<Unit> {
        val tiles = List(10) { Tile(100 + it * WIDTH, 50.0, WIDTH, pieces) }
        return ShardSimulation<Unit>(Random(7)).apply { assemble(kind, Vec(100.0, 59.0), tiles, HEIGHT) }
    }

    @Test
    fun `pieces return to where they belong before they fade`() {
        for (kind in ShatterKind.entries) {
            val simulation = returning(kind)
            var steps = 0
            while (simulation.isAssembling) {
                simulation.advance(0.001)
                steps++
            }
            assertTrue("$kind takes $steps ms", steps in 350..800)
            for ((i, shard) in simulation.shards.withIndex()) {
                val center = pieces[i % pieces.size].first.center
                assertEquals(100 + i / pieces.size * WIDTH + center.x, shard.x, 0.01)
                assertEquals(50 + center.y, shard.y, 0.01)
                assertEquals(0.0, shard.angle, 0.01)
                assertTrue(shard.opacity > 0.95)
            }
            simulation.advance(0.11)
            assertTrue(simulation.isIdle)
        }
    }

    @Test
    fun `pieces scatter in all directions and return one by one`() {
        val simulation = returning(ShatterKind.LINE)
        fun offsets() = simulation.shards.mapIndexed { i, shard ->
            val center = pieces[i % pieces.size].first.center
            Vec(shard.x - (100 + i / pieces.size * WIDTH + center.x), shard.y - (50 + center.y))
        }
        val start = offsets().map { hypot(it.x, it.y) }
        simulation.advance(0.08)
        val scattered = offsets()
        assertTrue("they burst out", scattered.sumOf { hypot(it.x, it.y) } > start.sum() * 1.5)
        val corners = scattered.groupingBy { (it.x > 0) to (it.y > 0) }.eachCount()
        assertEquals("$corners", 4, corners.size)

        simulation.advance(0.32)
        val distances = offsets().map { hypot(it.x, it.y) }
        assertTrue("some are home", distances.count { it < HEIGHT / 4 } > distances.size / 10)
        assertTrue("some are far away", distances.count { it > HEIGHT } > distances.size / 10)
    }

    @Test
    fun `a return starts scattered and replaces what was moving`() {
        val simulation = simulation(ShatterKind.LINE)
        simulation.assemble(ShatterKind.WORD, Vec(0.0, 0.0), listOf(Tile(100.0, 50.0, WIDTH, pieces)), HEIGHT)
        assertEquals(pieces.size, simulation.shards.size)
        assertTrue(simulation.cracks.isEmpty())
        assertTrue(simulation.shards.zip(pieces).all { (shard, piece) -> shard.y != 50 + piece.first.center.y })
        assertTrue(simulation.shards.all { it.opacity == 0.0 })
    }

    private fun tiles() = List(10) { Tile(100 + it * WIDTH, 50.0, WIDTH, pieces) }

    @Test
    fun `intensity changes how far pieces fly`() {
        val travelled = Intensity.entries.map { intensity ->
            val simulation = ShardSimulation<Unit>(Random(7))
            simulation.shatter(ShatterKind.WORD, Vec(100.0, 59.0), tiles(), HEIGHT, intensity = intensity)
            assertEquals(intensity.hasCracks, simulation.cracks.isNotEmpty())
            val start = simulation.shards.map { Vec(it.x, it.y) }
            simulation.advance(0.2)
            simulation.shards.zip(start).sumOf { (shard, from) -> hypot(shard.x - from.x, shard.y - from.y) }
        }
        assertEquals(travelled.sorted(), travelled)
    }

    @Test
    fun `every intensity ends in time`() {
        for (intensity in Intensity.entries) for (kind in ShatterKind.entries) {
            val simulation = ShardSimulation<Unit>(Random(7))
            simulation.shatter(kind, Vec(100.0, 59.0), tiles(), HEIGHT, intensity = intensity)
            simulation.advance(0.9)
            assertTrue("$kind $intensity", simulation.isIdle)
        }
    }

    @Test
    fun `reduced motion fades without moving`() {
        for (isAppearing in listOf(false, true)) {
            val simulation = ShardSimulation<Unit>(Random(7))
            if (isAppearing) simulation.fadeIn(tiles()) else simulation.fadeOut(tiles())
            assertEquals(isAppearing, simulation.isAssembling)
            val start = simulation.shards.map { Triple(it.x, it.y, it.angle) }
            val opacity = simulation.shards.first().opacity
            simulation.advance(0.1)
            assertEquals(start, simulation.shards.map { Triple(it.x, it.y, it.angle) })
            assertEquals(isAppearing, simulation.shards.first().opacity > opacity)
            simulation.advance(0.06)
            assertTrue(simulation.isIdle)
            assertFalse(simulation.isAssembling)
        }
    }

    @Test
    fun `a typing mark is faint, short and keeps clear of the character`() {
        for (isStill in listOf(false, true)) {
            val simulation = ShardSimulation<Unit>(Random(7))
            simulation.mark(Vec(100.0, 59.0), HEIGHT, isStill = isStill)
            val group = simulation.cracks.single()
            assertTrue(group.opacity < 0.5)
            assertTrue(group.cracks.flatMap { it.points }.all { hypot(it.x - 100, it.y - 59) > HEIGHT * 0.35 })
            assertEquals(isStill, group.cracks.all { it.visiblePoints(0.0) == it.points })
            simulation.advance(0.2)
            assertTrue(simulation.isIdle)
        }
    }

    @Test
    fun `never exceeds the piece limit and leaves room for more`() {
        val simulation = ShardSimulation<Unit>(Random(1))
        assertTrue(simulation.budget < ShardSimulation.MAX_SHARDS)
        repeat(500) { simulation.shatter(ShatterKind.CHARACTER, Vec(0.0, 0.0), listOf(Tile(0.0, 0.0, 8.0, pieces)), HEIGHT) }
        assertEquals(ShardSimulation.MAX_SHARDS, simulation.shards.size)
        assertEquals(0, simulation.budget)
    }

    private companion object {
        const val WIDTH = 8.0
        const val HEIGHT = 18.0
    }
}
