package io.github.ardakazanci.powershatter.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class Vec(val x: Double, val y: Double)

/** A convex piece of glass. */
class Piece(val outline: List<Vec>) {
    val area: Double
    val center: Vec

    init {
        var doubleArea = 0.0
        var cx = 0.0
        var cy = 0.0
        for (i in outline.indices) {
            val a = outline[i]
            val b = outline[(i + 1) % outline.size]
            val cross = a.x * b.y - b.x * a.y
            doubleArea += cross
            cx += (a.x + b.x) * cross
            cy += (a.y + b.y) * cross
        }
        area = abs(doubleArea) / 2
        center = Vec(cx / (3 * doubleArea), cy / (3 * doubleArea))
    }
}

/** Cuts a [width] by [height] pane into [count] convex pieces that cover it exactly. */
fun cutGlass(width: Double, height: Double, count: Int, random: Random): List<Piece> {
    require(width > 0 && height > 0 && count > 0)
    val pieces = mutableListOf(Piece(listOf(Vec(0.0, 0.0), Vec(width, 0.0), Vec(width, height), Vec(0.0, height))))
    while (pieces.size < count) {
        val largest = pieces.maxBy { it.area }
        pieces.remove(largest)
        pieces += split(largest, random)
    }
    return pieces
}

private fun split(piece: Piece, random: Random): List<Piece> {
    // Cut across the longest edge, off square and off center, so pieces don't look like tiles.
    val outline = piece.outline
    val longest = outline.indices.maxBy { length(outline[it], outline[(it + 1) % outline.size]) }
    val from = outline[longest]
    val to = outline[(longest + 1) % outline.size]
    val edge = atan2(to.y - from.y, to.x - from.x)
    val angle = edge + PI / 2 + random.nextDouble(-0.7, 0.7)
    val shift = length(from, to) * random.nextDouble(-0.12, 0.12)
    val through = Vec(piece.center.x + cos(edge) * shift, piece.center.y + sin(edge) * shift)
    val normal = Vec(-sin(angle), cos(angle))

    val halves = listOf(clip(outline, through, normal), clip(outline, through, Vec(-normal.x, -normal.y)))
    return halves.map(::Piece)
}

/** Keeps the part of a convex [outline] on the side of the line that [normal] points to. */
private fun clip(outline: List<Vec>, through: Vec, normal: Vec): List<Vec> {
    fun side(p: Vec) = (p.x - through.x) * normal.x + (p.y - through.y) * normal.y
    return buildList {
        for (i in outline.indices) {
            val a = outline[i]
            val b = outline[(i + 1) % outline.size]
            val sideA = side(a)
            val sideB = side(b)
            if (sideA >= 0) add(a)
            if ((sideA > 0 && sideB < 0) || (sideA < 0 && sideB > 0)) {
                val t = sideA / (sideA - sideB)
                add(Vec(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
    }
}

private fun length(a: Vec, b: Vec) = hypot(b.x - a.x, b.y - a.y)
