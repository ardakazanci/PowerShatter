package io.github.ardakazanci.powershatter.engine

/** How strongly a deletion breaks. Times are in seconds, and speeds are in line heights per second. */
enum class ShatterKind(
    /** The longest time the crack takes to reach the furthest character. */
    val maxSpread: Double,
    /** How long the pieces freeze once everything is cracked. The editor never waits. */
    val hitStop: Double,
    val force: Double,
    val minLifetime: Double,
    val maxLifetime: Double,
    val maxPieces: Int,
    /** The longest time a piece takes to fly back when the deletion is undone. */
    val returnTime: Double,
    /** Larger deletions crack first, and their pieces bounce off the text below. */
    val isLarge: Boolean,
) {
    CHARACTER(0.0, 0.0, 1.0, 0.28, 0.38, 6, 0.26, false),
    WORD(0.10, 0.0, 1.15, 0.34, 0.46, 6, 0.34, true),
    SELECTION(0.18, 0.0, 1.15, 0.36, 0.50, 5, 0.36, true),
    LINE(0.12, 0.05, 1.7, 0.50, 0.68, 5, 0.40, true),
}

/**
 * Decides when a character breaks and maps its age to the time its pieces have been moving.
 * The crack reaches it at [breakAt]. Its pieces freeze at [pauseAt] for [pause] seconds.
 */
class Timing(val breakAt: Double, private val pauseAt: Double = breakAt, private val pause: Double = 0.0) {
    init {
        require(breakAt <= pauseAt)
    }

    fun motionTime(age: Double): Double {
        val beforePause = (minOf(age, pauseAt) - breakAt).coerceAtLeast(0.0)
        val afterPause = (age - pauseAt - pause).coerceAtLeast(0.0)
        return beforePause + afterPause
    }
}
