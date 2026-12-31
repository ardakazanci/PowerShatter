package io.github.ardakazanci.powershatter.engine

/** Gold that runs into a crack, stays for a moment and fades. */
class Repair {
    var age = 0.0

    /** How much of the crack is filled, from 0 to 1. The gold starts fast and slows down. */
    val filled: Double get() = (age / FILL).coerceIn(0.0, 1.0).let { 1 - (1 - it) * (1 - it) }
    val opacity: Double get() = ((END - age) / FADE).coerceIn(0.0, 1.0)

    /** For reduced motion: all of the gold appears at once, gently. */
    val stillOpacity: Double get() = minOf(opacity, (age / STILL_FADE_IN).coerceIn(0.0, 1.0))
    val isOver: Boolean get() = age >= END

    private companion object {
        const val FILL = 0.45
        const val FADE = 0.5
        const val END = 1.4
        const val STILL_FADE_IN = 0.15
    }
}
