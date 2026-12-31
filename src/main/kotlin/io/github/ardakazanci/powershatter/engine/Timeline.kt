package io.github.ardakazanci.powershatter.engine

/** Maps the age of a piece, in seconds, to where it is on its path and how solid it looks. */
internal interface Timeline {
    fun pathTime(age: Double): Double
    fun opacity(age: Double): Double
    fun isOver(age: Double): Boolean
}

/** Follows the path forwards. The piece stays solid for the first part of the fall, then fades out. */
internal class Breaking(private val timing: Timing, private val lifetime: Double) : Timeline {
    override fun pathTime(age: Double) = timing.motionTime(age)

    override fun opacity(age: Double): Double {
        val fade = ((pathTime(age) / lifetime - SOLID_PART) / (1 - SOLID_PART)).coerceIn(0.0, 1.0)
        return 1 - fade * fade
    }

    override fun isOver(age: Double) = pathTime(age) >= lifetime

    private companion object {
        const val SOLID_PART = 0.35
    }
}

/**
 * Follows the path backwards, from [flight] seconds to its start. The piece sets off at [leavesAt],
 * waits in place until everything has arrived at [doneAt], then fades to reveal the real text.
 */
internal class Returning(
    private val leavesAt: Double, private val flight: Double, private val doneAt: Double,
) : Timeline {
    override fun pathTime(age: Double): Double {
        val progress = ((age - leavesAt) / flight).coerceIn(0.0, 1.0)
        // Starts slowly and snaps into place.
        return flight * (1 - progress * progress)
    }

    override fun opacity(age: Double): Double {
        val appear = ((age - leavesAt) / APPEAR).coerceIn(0.0, 1.0)
        val settle = (1 - (age - doneAt) / SETTLE).coerceIn(0.0, 1.0)
        return appear * settle
    }

    override fun isOver(age: Double) = age >= doneAt + SETTLE

    private companion object {
        const val APPEAR = 0.08
        const val SETTLE = 0.1
    }
}
