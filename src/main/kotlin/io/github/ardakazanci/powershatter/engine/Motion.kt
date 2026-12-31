package io.github.ardakazanci.powershatter.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Where the center of a piece is, and how it looks there. */
internal class Pose(val x: Double, val y: Double, val angle: Double, val opacity: Double)

/** Moves a piece. Everything depends only on its age in seconds, so it's the same at any frame rate. */
internal interface Motion {
    fun at(age: Double): Pose
    fun isOver(age: Double): Boolean
}

/** Falls along [path]. The piece stays solid for the first part, then fades out. */
internal class Falling(
    private val path: List<Segment>, private val timing: Timing, private val lifetime: Double,
) : Motion {
    override fun at(age: Double): Pose {
        val time = timing.motionTime(age)
        val segment = path.last { it.start <= time }
        val fade = ((time / lifetime - SOLID_PART) / (1 - SOLID_PART)).coerceIn(0.0, 1.0)
        return Pose(segment.x(time), segment.y(time), segment.angle(time), 1 - fade * fade)
    }

    override fun isOver(age: Double) = timing.motionTime(age) >= lifetime

    private companion object {
        const val SOLID_PART = 0.35
    }
}

/** Stays at [place] and only fades, in or out, in [seconds]. */
internal class Fading(private val place: Vec, private val seconds: Double, private val isAppearing: Boolean) : Motion {
    override fun at(age: Double): Pose {
        val part = (age / seconds).coerceIn(0.0, 1.0)
        return Pose(place.x, place.y, 0.0, if (isAppearing) part else 1 - part)
    }

    override fun isOver(age: Double) = age >= seconds
}

/**
 * Brings a piece back to [home]. It bursts out in a random direction and tumbles until [leavesAt], then
 * flies home on its own curve in [flight] seconds and clicks into place. Once everything is there, at
 * [doneAt], it fades to reveal the real text.
 */
internal class Returning(
    private val home: Vec, lineHeight: Double, force: Double, random: Random,
    private val leavesAt: Double, private val flight: Double, private val doneAt: Double,
) : Motion {
    private val away: Vec
    private val bend: Vec
    private val drift = Vec(
        lineHeight * random.nextDouble(-MAX_DRIFT, MAX_DRIFT), lineHeight * random.nextDouble(-MAX_DRIFT, MAX_DRIFT),
    )
    private val turn = random.nextDouble(1.0, 2.5) * PI * random.nextSign()
    private val idleSpin = random.nextDouble(-MAX_IDLE_SPIN, MAX_IDLE_SPIN)
    private val pull = random.nextDouble(1.3, 2.4)

    init {
        val direction = random.nextDouble(2 * PI)
        val distance = lineHeight * force * random.nextDouble(MIN_SCATTER, MAX_SCATTER)
        away = Vec(cos(direction) * distance * SCATTER_WIDTH, sin(direction) * distance)
        // Off to one side of the straight line home.
        val side = random.nextDouble(0.3, 0.9) * random.nextSign()
        bend = Vec(home.x + away.x / 2 - away.y * side, home.y + away.y / 2 + away.x / SCATTER_WIDTH * side)
    }

    override fun at(age: Double): Pose {
        val waited = minOf(age, leavesAt)
        val t = progress(((age - leavesAt) / flight).coerceIn(0.0, 1.0))
        val burst = 1 - BURST * exp(-age / BURST_TIME)
        val startX = home.x + away.x * burst + drift.x * waited
        val startY = home.y + away.y * burst + drift.y * waited
        val rest = 1 - t
        return Pose(
            x = rest * rest * startX + 2 * rest * t * bend.x + t * t * home.x,
            y = rest * rest * startY + 2 * rest * t * bend.y + t * t * home.y,
            angle = rest * (turn + idleSpin * waited),
            opacity = (age / APPEAR).coerceIn(0.0, 1.0) * (1 - (age - doneAt) / SETTLE).coerceIn(0.0, 1.0),
        )
    }

    /** Speeds up all the way home, shoots slightly past it, and comes back. */
    private fun progress(p: Double): Double =
        if (p < ARRIVAL) (p / ARRIVAL).pow(pull) else 1 + OVERSHOOT * sin(PI * (p - ARRIVAL) / (1 - ARRIVAL))

    override fun isOver(age: Double) = age >= doneAt + SETTLE

    private companion object {
        const val APPEAR = 0.05

        /** The part of the way out that a piece still has to cover when it appears, and how fast it slows down. */
        const val BURST = 0.6
        const val BURST_TIME = 0.07

        const val SETTLE = 0.1
        const val ARRIVAL = 0.78
        const val OVERSHOOT = 0.06

        /** In line heights. Wider than tall, so pieces of different characters mix. */
        const val MIN_SCATTER = 0.7
        const val MAX_SCATTER = 2.6
        const val SCATTER_WIDTH = 1.6

        /** In line heights per second. */
        const val MAX_DRIFT = 4.0
        const val MAX_IDLE_SPIN = 14.0
    }
}

private fun Random.nextSign() = if (nextBoolean()) 1 else -1
