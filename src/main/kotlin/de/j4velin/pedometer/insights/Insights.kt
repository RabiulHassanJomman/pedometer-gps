package de.j4velin.pedometer.insights

import de.j4velin.pedometer.gps.Profile
import de.j4velin.pedometer.gps.digestionKcal

/** What was recorded on one day */
data class DayRecord(
    /** Local midnight */
    val start: Long,
    val steps: Int,
    /** Walking distance measured with GPS */
    val gpsWalkMeters: Double,
    val vehicleMeters: Double,
    /** The walks that started on this day */
    val walks: List<Walk>,
    /** Whether the app recorded anything on this day: false before it was installed */
    val recorded: Boolean = true,
)

/** The figures the dashboard shows for one day */
data class DayFigures(
    val start: Long,
    val steps: Int,
    val goalReached: Boolean,
    /** Walking distance: GPS while it was on, the steps for the rest of the day */
    val meters: Double,
    /** Energy burned, or null without a profile */
    val kcal: Double?,
    /** Average walking speed in m/s while moving, over the day's walks; null without walks */
    val speed: Double?,
    val vehicleMeters: Double,
)

object Insights {

    private const val DAY_MS = 24 * 60 * 60_000L

    /**
     * @param days oldest first; the last one may be today
     * @param stride step length in m
     * @param now for the part of today that has passed
     */
    fun figures(
        days: List<DayRecord>, stride: Double, goal: Int, profile: Profile?, now: Long,
    ): List<DayFigures> = days.map { day ->
        // GPS covers the time tracking was on, the steps cover the whole day: take the larger one
        val meters = maxOf(day.gpsWalkMeters, day.steps * stride)
        val kcal = profile?.takeIf { day.recorded }?.let {
            val passed = ((now - day.start).toDouble() / DAY_MS).coerceIn(0.0, 1.0)
            val resting = it.restingPerDay * passed
            val walking = it.walkingKcal(meters)
            resting + walking + digestionKcal(resting, walking)
        }
        val walkMs = day.walks.sumOf { it.movingMs }
        DayFigures(
            start = day.start,
            steps = day.steps,
            goalReached = goal > 0 && day.steps >= goal,
            meters = meters,
            kcal = kcal,
            speed = if (walkMs > 0) day.walks.sumOf { it.movingMeters } / (walkMs / 1000.0) else null,
            vehicleMeters = day.vehicleMeters,
        )
    }

    /** The walks that started in each day, for days given by their local midnights */
    fun walksByDay(walks: List<Walk>, midnights: List<Long>): List<List<Walk>> =
        midnights.mapIndexed { i, start ->
            val end = midnights.getOrNull(i + 1) ?: (start + DAY_MS)
            walks.filter { it.start in start until end }
        }
}
