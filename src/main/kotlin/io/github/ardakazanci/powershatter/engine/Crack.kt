package io.github.ardakazanci.powershatter.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** A jagged line. It has grown to point `i` at `reachedAt[i]` seconds. */
class Crack(val points: List<Vec>, val reachedAt: List<Double>, val isBranch: Boolean) {
    init {
        require(points.size == reachedAt.size && points.size > 1)
    }

    /** The part of the line that's visible at [time], or an empty list if it hasn't started. */
    fun visiblePoints(time: Double): List<Vec> {
        if (time <= reachedAt.first()) return emptyList()
        val next = reachedAt.indexOfFirst { it > time }
        if (next == -1) return points
        val from = points[next - 1]
        val to = points[next]
        val part = (time - reachedAt[next - 1]) / (reachedAt[next] - reachedAt[next - 1])
        return points.subList(0, next) + Vec(from.x + (to.x - from.x) * part, from.y + (to.y - from.y) * part)
    }
}

/** The area that one line of deleted text covered. */
internal class Row(val left: Double, val right: Double, val middle: Double)

/** Grows cracks away from [origin]. [reach] gives the time a point is reached. */
internal fun growCracks(
    origin: Vec, rows: List<Row>, lineHeight: Double, reach: (Vec) -> Double, random: Random,
): List<Crack> =
    if (rows.size <= MAX_CRACKED_ROWS) crackRows(origin, rows, lineHeight, reach, random)
    else crackBlock(origin, rows, lineHeight, reach, random)

/** Breaks a tall block like one pane, with a fixed number of rays, so the cost doesn't grow with its height. */
private fun crackBlock(
    origin: Vec, rows: List<Row>, lineHeight: Double, reach: (Vec) -> Double, random: Random,
): List<Crack> = buildList {
    val left = rows.minOf { it.left }
    val right = rows.maxOf { it.right }
    val top = rows.minOf { it.middle } - lineHeight / 2
    val bottom = rows.maxOf { it.middle } + lineHeight / 2
    for (ray in 0 until RAYS) {
        val angle = 2 * PI * (ray + random.nextDouble(-0.3, 0.3)) / RAYS
        val direction = Vec(cos(angle), sin(angle))
        val length = minOf(
            distanceToEdge(origin.x, direction.x, left, right),
            distanceToEdge(origin.y, direction.y, top, bottom),
        )
        if (length < lineHeight) continue
        val steps = ceil(length / (lineHeight * 2)).toInt().coerceIn(2, MAX_RAY_STEPS)
        val points = mutableListOf(origin)
        for (step in 1..steps) {
            val along = length * step / steps
            val aside = lineHeight * random.nextDouble(-0.5, 0.5)
            points += Vec(
                (origin.x + direction.x * along - direction.y * aside).coerceIn(left, right),
                (origin.y + direction.y * along + direction.x * aside).coerceIn(top, bottom),
            )
        }
        add(Crack(points, increasing(points.map(reach)), isBranch = false))
    }
}

private fun distanceToEdge(from: Double, direction: Double, low: Double, high: Double): Double = when {
    direction > 1e-6 -> (high - from) / direction
    direction < -1e-6 -> (low - from) / direction
    else -> Double.MAX_VALUE
}

/** Runs a crack with branches through every row. */
private fun crackRows(
    origin: Vec, rows: List<Row>, lineHeight: Double, reach: (Vec) -> Double, random: Random,
): List<Crack> = buildList {
    for (row in rows) {
        val startX = origin.x.coerceIn(row.left, row.right)
        val start = Vec(startX, row.middle + lineHeight * random.nextDouble(-0.15, 0.15))
        for (end in listOf(row.left, row.right)) {
            val length = end - startX
            if (abs(length) < lineHeight * 0.2) continue
            val steps = ceil(abs(length) / (lineHeight * 0.7)).toInt().coerceIn(2, MAX_STEPS)
            val points = mutableListOf(start)
            for (step in 1..steps) {
                val jitter = if (step == steps) 0.0 else random.nextDouble(-0.25, 0.25)
                val x = startX + length * (step + jitter) / steps
                points += Vec(x, row.middle + lineHeight * random.nextDouble(-0.32, 0.32))
                if (random.nextDouble() < 0.45) add(branch(points.last(), sign(length), lineHeight, reach, random))
            }
            add(Crack(points, increasing(points.map(reach)), isBranch = false))
        }
    }
}

private fun branch(from: Vec, direction: Double, lineHeight: Double, reach: (Vec) -> Double, random: Random): Crack {
    val up = if (random.nextBoolean()) 1 else -1
    val points = mutableListOf(from)
    repeat(2) {
        val last = points.last()
        points += Vec(
            last.x + direction * lineHeight * random.nextDouble(0.05, 0.4),
            last.y + up * lineHeight * random.nextDouble(0.15, 0.4),
        )
    }
    val start = reach(from)
    return Crack(points, listOf(start, start + 0.02, start + 0.04), isBranch = true)
}

/** Reach times can repeat when points are equally far away, but a line has to grow in order. */
private fun increasing(times: List<Double>): List<Double> {
    var last = Double.NEGATIVE_INFINITY
    return times.map { time -> maxOf(time, last + 1e-4).also { last = it } }
}

private const val MAX_STEPS = 40
private const val MAX_CRACKED_ROWS = 4
private const val RAYS = 14
private const val MAX_RAY_STEPS = 16
