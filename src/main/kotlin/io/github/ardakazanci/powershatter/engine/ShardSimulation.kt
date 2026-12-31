package io.github.ardakazanci.powershatter.engine

import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

/** A flying piece. [x] and [y] are the position of its center; [content] is whatever the renderer draws there. */
class Shard<T> internal constructor(
    val content: T,
    private val motion: Motion,
) {
    private var age = 0.0
    private var pose = motion.at(age)

    val x: Double get() = pose.x
    val y: Double get() = pose.y
    val angle: Double get() = pose.angle
    val opacity: Double get() = pose.opacity
    val isGone: Boolean get() = motion.isOver(age)

    internal fun advance(seconds: Double) {
        age += seconds
        pose = motion.at(age)
    }
}

/** Cracks of one deletion. They grow, stay until the pieces break away, and fade. */
class CrackGroup internal constructor(val cracks: List<Crack>, private val breakAt: Double) {
    var age = 0.0
        private set

    val opacity: Double get() = (1 - (age - breakAt) / CRACK_FADE).coerceIn(0.0, 1.0)
    val isGone: Boolean get() = age >= breakAt + CRACK_FADE

    internal fun advance(seconds: Double) {
        age += seconds
    }

    private companion object {
        const val CRACK_FADE = 0.12
    }
}

/** A character cut into pieces. [x] and [y] are its top left corner. */
class Tile<T>(val x: Double, val y: Double, val width: Double, val pieces: List<Pair<Piece, T>>)

/** Spreads out from the caret and reaches every tile in turn. */
private class Wave(kind: ShatterKind, origin: Vec, tiles: List<Tile<*>>, private val lineHeight: Double) {
    val rows: List<Row> = tiles.groupBy { it.y }.map { (y, row) ->
        Row(row.minOf { it.x }, row.maxOf { it.x + it.width }, y + lineHeight / 2)
    }
    val start = Vec(
        origin.x.coerceIn(rows.minOf { it.left }, rows.maxOf { it.right }),
        origin.y.coerceIn(rows.minOf { it.middle }, rows.maxOf { it.middle }),
    )
    private val furthest = rows.maxOf { max(distance(Vec(it.left, it.middle)), distance(Vec(it.right, it.middle))) }

    /** When it reaches the furthest tile. */
    val spread: Double = minOf(kind.maxSpread, furthest / (lineHeight * SPEED))

    fun reach(p: Vec): Double = spread * (distance(p) / max(furthest, 1.0)).coerceAtMost(1.0)
    fun reach(tile: Tile<*>): Double = reach(Vec(tile.x + tile.width / 2, tile.y + lineHeight / 2))

    private fun distance(p: Vec) = hypot(p.x - start.x, p.y - start.y)

    private companion object {
        /** In line heights per second. */
        const val SPEED = 50.0
    }
}

class ShardSimulation<T>(private val random: Random = Random.Default) {
    private val active = ArrayList<Shard<T>>()
    private val activeCracks = ArrayList<CrackGroup>()

    private var assemblyLeft = 0.0

    /** True while pieces are still on their way back. After that they fade over the real text. */
    val isAssembling: Boolean get() = assemblyLeft > 0

    val shards: List<Shard<T>> get() = active
    val cracks: List<CrackGroup> get() = activeCracks
    val isIdle: Boolean get() = active.isEmpty() && activeCracks.isEmpty()

    /**
     * Breaks the [tiles] of one deletion, starting from [origin]. Speeds scale with [lineHeight],
     * so the effect looks the same at any font size.
     */
    fun shatter(
        kind: ShatterKind, origin: Vec, tiles: List<Tile<T>>, lineHeight: Double, ledges: List<Ledge> = emptyList(),
    ) {
        if (tiles.isEmpty()) return
        val wave = Wave(kind, origin, tiles, lineHeight)
        val pauseAt = if (kind.hitStop > 0) wave.spread + CRACKED_BEFORE_PAUSE else wave.spread
        for (tile in tiles) {
            val timing = Timing(wave.reach(tile), pauseAt, kind.hitStop)
            breakTile(kind, tile, lineHeight, timing, ledges)
        }
        if (kind.isLarge) {
            val cracks = growCracks(wave.start, wave.rows, lineHeight, { wave.reach(it) }, random)
            if (cracks.isNotEmpty()) activeCracks += CrackGroup(cracks, pauseAt + kind.hitStop)
        }
    }

    private fun breakTile(kind: ShatterKind, tile: Tile<T>, lineHeight: Double, timing: Timing, ledges: List<Ledge>) {
        for ((piece, content) in tile.pieces) {
            if (active.size >= MAX_SHARDS) return
            val lifetime = random.nextDouble(kind.minLifetime, kind.maxLifetime)
            val path = planPath(launch(kind.force, tile, piece, lineHeight), ledges, piece, lineHeight, lifetime, random)
            active += Shard(content, Falling(path, timing, lifetime))
        }
    }

    /**
     * Scatters the pieces of [tiles] and flies them back into place. The ones furthest from [origin] tend to
     * go first, but every piece has its own start, speed and curve. It replaces everything else that's
     * moving, so quick undos don't pile up.
     */
    fun assemble(kind: ShatterKind, origin: Vec, tiles: List<Tile<T>>, lineHeight: Double) {
        clear()
        if (tiles.isEmpty()) return
        val wave = Wave(kind, origin, tiles, lineHeight)
        val longestWait = kind.returnTime * STRAGGLING
        val doneAt = wave.spread + longestWait + kind.returnTime
        for (tile in tiles) {
            for ((piece, content) in tile.pieces) {
                if (active.size >= MAX_SHARDS) break
                val home = Vec(tile.x + piece.center.x, tile.y + piece.center.y)
                val leavesAt = wave.spread - wave.reach(tile) + random.nextDouble(longestWait)
                val flight = kind.returnTime * random.nextDouble(FASTEST_FLIGHT, 1.0)
                active += Shard(content, Returning(home, lineHeight, kind.force, random, leavesAt, flight, doneAt))
            }
        }
        assemblyLeft = doneAt
    }

    private fun launch(force: Double, tile: Tile<T>, piece: Piece, lineHeight: Double): Segment {
        val outward = (piece.center.x - tile.width / 2) / max(tile.width, 1.0)
        val height = piece.center.y / lineHeight - 0.5
        return Segment(
            start = 0.0,
            x = tile.x + piece.center.x,
            y = tile.y + piece.center.y,
            velocityX = lineHeight * force * (outward * 5.0 + random.nextDouble(-1.2, 1.2)),
            velocityY = lineHeight * force * (height * 2.5 - random.nextDouble(0.8, 3.0)),
            gravity = lineHeight * GRAVITY,
            angle = 0.0,
            spin = force * random.nextDouble(-7.0, 7.0),
        )
    }

    fun advance(seconds: Double) {
        active.forEach { it.advance(seconds) }
        active.removeIf { it.isGone }
        activeCracks.forEach { it.advance(seconds) }
        activeCracks.removeIf { it.isGone }
        assemblyLeft -= seconds
    }

    fun clear() {
        active.clear()
        activeCracks.clear()
        assemblyLeft = 0.0
    }

    /** How many pieces new deletions can use. Some room is always left for the ones that follow. */
    val budget: Int get() = share(MAX_SHARDS - active.size)
    val budgetWhenEmpty: Int get() = share(MAX_SHARDS)

    private fun share(free: Int) = (free * 3 + 4) / 5

    companion object {
        const val MAX_SHARDS = 600

        /** In line heights per second squared. */
        private const val GRAVITY = 42.0

        /** Lets the pieces come apart a little before they freeze, so the pause is visible. */
        private const val CRACKED_BEFORE_PAUSE = 0.02

        /** How long a returning piece may wait, and how short its flight may be, compared to the longest flight. */
        private const val STRAGGLING = 0.55
        private const val FASTEST_FLIGHT = 0.6
    }
}
