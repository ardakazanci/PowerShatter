package io.github.ardakazanci.powershatter.engine

import kotlin.math.hypot
import kotlin.math.max
import kotlin.random.Random

/** A flying piece. [x] and [y] are the position of its center; [content] is whatever the renderer draws there. */
class Shard<T> internal constructor(
    val content: T,
    private val path: List<Segment>,
    private val timing: Timing,
    private val lifetime: Double,
) {
    private var age = 0.0
    private var time = 0.0
    private var segment = path.first()

    val x: Double get() = segment.x(time)
    val y: Double get() = segment.y(time)
    val angle: Double get() = segment.angle(time)
    val isGone: Boolean get() = time >= lifetime

    /** Stays solid for the first part of the fall, then fades out. */
    val opacity: Double
        get() {
            val fade = ((time / lifetime - SOLID_PART) / (1 - SOLID_PART)).coerceIn(0.0, 1.0)
            return 1 - fade * fade
        }

    internal fun advance(seconds: Double) {
        age += seconds
        time = timing.motionTime(age)
        segment = path.last { it.start <= time }
    }

    private companion object {
        const val SOLID_PART = 0.35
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

class ShardSimulation<T>(private val random: Random = Random.Default) {
    private val active = ArrayList<Shard<T>>()
    private val activeCracks = ArrayList<CrackGroup>()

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
        val rows = tiles.groupBy { it.y }.map { (y, row) ->
            Row(row.minOf { it.x }, row.maxOf { it.x + it.width }, y + lineHeight / 2)
        }
        val start = Vec(
            origin.x.coerceIn(rows.minOf { it.left }, rows.maxOf { it.right }),
            origin.y.coerceIn(rows.minOf { it.middle }, rows.maxOf { it.middle }),
        )
        fun distance(p: Vec) = hypot(p.x - start.x, p.y - start.y)
        val furthest = rows.maxOf { max(distance(Vec(it.left, it.middle)), distance(Vec(it.right, it.middle))) }
        val spread = minOf(kind.maxSpread, furthest / (lineHeight * CRACK_SPEED))
        fun reach(p: Vec) = spread * (distance(p) / max(furthest, 1.0)).coerceAtMost(1.0)

        val pauseAt = if (kind.hitStop > 0) spread + CRACKED_BEFORE_PAUSE else spread
        for (tile in tiles) {
            val timing = Timing(reach(Vec(tile.x + tile.width / 2, tile.y + lineHeight / 2)), pauseAt, kind.hitStop)
            breakTile(kind, tile, lineHeight, timing, ledges)
        }
        if (kind.isLarge) {
            val cracks = growCracks(start, rows, lineHeight, ::reach, random)
            if (cracks.isNotEmpty()) activeCracks += CrackGroup(cracks, pauseAt + kind.hitStop)
        }
    }

    private fun breakTile(kind: ShatterKind, tile: Tile<T>, lineHeight: Double, timing: Timing, ledges: List<Ledge>) {
        for ((piece, content) in tile.pieces) {
            if (active.size >= MAX_SHARDS) return
            val outward = (piece.center.x - tile.width / 2) / max(tile.width, 1.0)
            val height = piece.center.y / lineHeight - 0.5
            val lifetime = random.nextDouble(kind.minLifetime, kind.maxLifetime)
            val first = Segment(
                start = 0.0,
                x = tile.x + piece.center.x,
                y = tile.y + piece.center.y,
                velocityX = lineHeight * kind.force * (outward * 5.0 + random.nextDouble(-1.2, 1.2)),
                velocityY = lineHeight * kind.force * (height * 2.5 - random.nextDouble(0.8, 3.0)),
                gravity = lineHeight * GRAVITY,
                angle = 0.0,
                spin = kind.force * random.nextDouble(-7.0, 7.0),
            )
            active += Shard(content, planPath(first, ledges, piece, lineHeight, lifetime, random), timing, lifetime)
        }
    }

    fun advance(seconds: Double) {
        active.forEach { it.advance(seconds) }
        active.removeIf { it.isGone }
        activeCracks.forEach { it.advance(seconds) }
        activeCracks.removeIf { it.isGone }
    }

    fun clear() {
        active.clear()
        activeCracks.clear()
    }

    /** How many pieces new deletions can use. Some room is always left for the ones that follow. */
    val budget: Int get() = ((MAX_SHARDS - active.size) * 3 + 4) / 5

    companion object {
        const val MAX_SHARDS = 600

        /** In line heights per second squared. */
        private const val GRAVITY = 42.0

        /** In line heights per second. */
        private const val CRACK_SPEED = 50.0

        /** Lets the pieces come apart a little before they freeze, so the pause is visible. */
        private const val CRACKED_BEFORE_PAUSE = 0.02
    }
}
