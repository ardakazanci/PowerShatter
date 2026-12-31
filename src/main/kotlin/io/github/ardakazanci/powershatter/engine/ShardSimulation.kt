package io.github.ardakazanci.powershatter.engine

import kotlin.math.max
import kotlin.random.Random

/** A flying piece. [x] and [y] are the position of its center; [content] is whatever the renderer draws there. */
class Shard<T>(
    val content: T,
    private val startX: Double,
    private val startY: Double,
    private val velocityX: Double,
    private val velocityY: Double,
    private val gravity: Double,
    private val spin: Double,
    private val lifetime: Double,
) {
    private var age = 0.0

    // Position depends only on age, so the path is the same at any frame rate.
    val x: Double get() = startX + velocityX * age
    val y: Double get() = startY + velocityY * age + gravity * age * age / 2
    val angle: Double get() = spin * age
    val isGone: Boolean get() = age >= lifetime

    /** Stays solid for the first part of the fall, then fades out. */
    val opacity: Double
        get() {
            val fade = ((age / lifetime - SOLID_PART) / (1 - SOLID_PART)).coerceIn(0.0, 1.0)
            return 1 - fade * fade
        }

    internal fun advance(seconds: Double) {
        age += seconds
    }

    private companion object {
        const val SOLID_PART = 0.35
    }
}

class ShardSimulation<T>(private val random: Random = Random.Default) {
    private val active = ArrayList<Shard<T>>()

    val shards: List<Shard<T>> get() = active
    val isIdle: Boolean get() = active.isEmpty()

    /**
     * Breaks a character whose top left corner is at [x], [y]. Speeds scale with [lineHeight],
     * so the effect looks the same at any font size.
     */
    fun shatter(x: Double, y: Double, width: Double, lineHeight: Double, pieces: List<Pair<Piece, T>>) {
        if (active.size + pieces.size > MAX_SHARDS) return
        for ((piece, content) in pieces) {
            val outward = (piece.center.x - width / 2) / max(width, 1.0)
            val height = piece.center.y / lineHeight - 0.5
            active += Shard(
                content = content,
                startX = x + piece.center.x,
                startY = y + piece.center.y,
                velocityX = lineHeight * (outward * 5.0 + random.nextDouble(-1.2, 1.2)),
                velocityY = lineHeight * (height * 2.5 - random.nextDouble(0.8, 3.0)),
                gravity = lineHeight * GRAVITY,
                spin = random.nextDouble(-7.0, 7.0),
                lifetime = random.nextDouble(MIN_LIFETIME, MAX_LIFETIME),
            )
        }
    }

    fun advance(seconds: Double) {
        active.forEach { it.advance(seconds) }
        active.removeIf { it.isGone }
    }

    fun clear() = active.clear()

    companion object {
        const val MAX_SHARDS = 600
        const val MIN_LIFETIME = 0.28
        const val MAX_LIFETIME = 0.38

        /** In line heights per second squared. */
        private const val GRAVITY = 42.0
    }
}
