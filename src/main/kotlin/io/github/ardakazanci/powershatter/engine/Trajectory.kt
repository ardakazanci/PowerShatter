package io.github.ardakazanci.powershatter.engine

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** The top edge of visible text that pieces can land on. */
data class Ledge(val left: Double, val right: Double, val top: Double)

/** Part of a path between two bounces, starting at [start] seconds. */
class Segment(
    val start: Double,
    private val x: Double,
    private val y: Double,
    private val velocityX: Double,
    private val velocityY: Double,
    private val gravity: Double,
    private val angle: Double,
    private val spin: Double,
) {
    fun x(time: Double) = x + velocityX * (time - start)
    fun y(time: Double) = y + velocityY * (time - start) + gravity * (time - start) * (time - start) / 2
    fun angle(time: Double) = angle + spin * (time - start)

    /** Lands on the first ledge below. [reach] is the distance from the center of the piece to its bottom. */
    internal fun bounce(ledges: List<Ledge>, reach: Double, before: Double, slowest: Double, random: Random): Segment? {
        var landing = Double.MAX_VALUE
        for (ledge in ledges) {
            val drop = ledge.top - reach - y
            if (drop < -EPSILON) continue
            val time = start + (-velocityY + sqrt(velocityY * velocityY + 2 * gravity * drop.coerceAtLeast(0.0))) / gravity
            if (time > start + EPSILON && time < landing && x(time) in ledge.left..ledge.right) landing = time
        }
        if (landing >= before) return null

        val speed = velocityY + gravity * (landing - start)
        val up = speed * random.nextDouble(0.4, 0.62)
        val rests = up < slowest
        return Segment(
            start = landing,
            x = x(landing),
            y = y(landing),
            velocityX = if (rests) 0.0 else velocityX * 0.75,
            velocityY = if (rests) 0.0 else -up,
            gravity = if (rests) 0.0 else gravity,
            angle = angle(landing),
            spin = if (rests) 0.0 else -spin * 0.6,
        )
    }

    internal val isResting: Boolean get() = gravity == 0.0

    private companion object {
        const val EPSILON = 1e-6
    }
}

/**
 * Plans the whole path up front. Position depends only on time, so it's the same at any frame rate,
 * and no collision checks are needed while drawing.
 */
internal fun planPath(
    first: Segment, ledges: List<Ledge>, piece: Piece, lineHeight: Double, lifetime: Double, random: Random,
): List<Segment> {
    if (ledges.isEmpty()) return listOf(first)
    val reach = sqrt(abs(piece.area)) / 2
    val path = mutableListOf(first)
    while (path.size <= MAX_BOUNCES && !path.last().isResting) {
        path += path.last().bounce(ledges, reach, lifetime, lineHeight * SLOWEST_BOUNCE, random) ?: break
    }
    return path
}

private const val MAX_BOUNCES = 4
private const val SLOWEST_BOUNCE = 1.5
