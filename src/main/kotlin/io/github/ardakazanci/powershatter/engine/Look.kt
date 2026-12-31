package io.github.ardakazanci.powershatter.engine

/** How strong effects are. Except for [mark], the numbers multiply the usual values. */
enum class Intensity(
    val force: Double,
    val gravity: Double,
    val pieces: Double,
    val time: Double,
    val hitStop: Double,
    val hasCracks: Boolean,
    /** How visible the cracks around typed characters and on lines with errors are, from 0 to 1. */
    val mark: Double,
) {
    SUBTLE(0.55, 0.6, 0.5, 0.8, 0.0, false, 0.3),
    NORMAL(1.0, 1.0, 1.0, 1.0, 1.0, true, 0.45),
    MAXIMUM(1.5, 1.0, 1.5, 1.0, 1.5, true, 0.7);

    fun maxPieces(kind: ShatterKind): Int = (kind.maxPieces * pieces).toInt()
}

/** How effects should look. With [isReducedMotion], text only fades, and nothing moves. */
data class Look(val intensity: Intensity = Intensity.NORMAL, val isReducedMotion: Boolean = false)
