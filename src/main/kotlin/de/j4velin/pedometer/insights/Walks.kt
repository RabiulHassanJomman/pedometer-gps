package de.j4velin.pedometer.insights

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A recorded GPS position, as [de.j4velin.pedometer.gps.TrackStore] keeps it */
data class TrackPoint(
    val time: Long,
    val lat: Double,
    val lon: Double,
    val vehicle: Boolean,
    /** The step counter's total at this point, if it was recorded */
    val steps: Int? = null,
)

/**
 * One walk, or with [vehicle] one ride, found in the recorded route
 *
 * @param movingMs the time spent moving, without stops at a crossing or in a shop
 * @param movingMeters the distance covered in [movingMs]
 */
data class Walk(
    val start: Long,
    val end: Long,
    val meters: Double,
    val movingMs: Long = end - start,
    val movingMeters: Double = meters,
    val vehicle: Boolean = false,
    /** Steps counted during it, if the route recorded them */
    val steps: Int? = null,
) {
    val durationMs: Long get() = end - start

    /** Average speed while moving, in m/s */
    val speed: Double get() = if (movingMs > 0) movingMeters / (movingMs / 1000.0) else 0.0
}

object Walks {
    /** A longer gap between two points ends the walk: GPS was off, or the user stayed put */
    const val MAX_GAP_MS = 5 * 60_000L

    /**
     * A point is saved every few meters of movement, so a longer time to the next one means the
     * user stood still for part of it: that time does not count for the speed
     */
    private const val MAX_MOVING_GAP_MS = 20_000L

    /**
     * Faster than 10 km/h is not walking: the first seconds in a vehicle, before the detection
     * notices it, or a GPS glitch. Such stretches count for neither distance nor time.
     */
    private const val MAX_WALKING_SPEED = 10 / 3.6

    /** A longer jump between two points is a GPS glitch or a gap in the recording */
    private const val MAX_JUMP_M = 500.0

    /**
     * GPS jumps around by 5 to 15 m while the phone lies still, and these jumps add up to
     * hundreds of meters. Distance counts as getting somewhere only once the user is this far
     * from where they last were.
     */
    private const val SETTLED_M = 25.0

    /**
     * A walk gets somewhere for most of its distance: 67 to 94% in real walks. GPS drift around
     * one spot covers a quarter of it.
     */
    private const val MIN_SETTLED_SHARE = 0.5

    /** Shorter stretches are moving around a room or GPS noise, not a walk */
    private const val MIN_METERS = 100.0
    private const val MIN_DURATION_MS = 60_000L

    /**
     * The walks in [points], oldest first. A walk is a run of walking points without long gaps;
     * a vehicle point ends it.
     */
    fun find(points: List<TrackPoint>): List<Walk> {
        val walks = mutableListOf<Walk>()
        var start: TrackPoint? = null
        var last: TrackPoint? = null
        /** The last point reached at walking speed: where the walk ends */
        var end: TrackPoint? = null
        var meters = 0.0
        var movingMs = 0L
        var movingMeters = 0.0
        /** The walk's points, for [settled] */
        val route = mutableListOf<TrackPoint>()

        fun finish() {
            val s = start ?: return
            val e = end ?: return
            if (meters >= MIN_METERS && e.time - s.time >= MIN_DURATION_MS &&
                settled(route) >= meters * MIN_SETTLED_SHARE
            ) {
                walks += Walk(s.time, e.time, meters, movingMs, movingMeters, steps = steps(s, e))
            }
            start = null
            meters = 0.0
            movingMs = 0L
            movingMeters = 0.0
            route.clear()
        }

        for (p in points.sortedBy { it.time }) {
            if (p.vehicle) {
                finish()
                last = null
                continue
            }
            val prev = last
            val step = prev?.let { distance(it, p) }
            if (prev == null || start == null || p.time - prev.time > MAX_GAP_MS || step!! > MAX_JUMP_M) {
                finish()
                start = p
                end = p
                route += p
            } else {
                val gap = p.time - prev.time
                val fast = gap > 0 && step / (gap / 1000.0) > MAX_WALKING_SPEED
                if (!fast) {
                    meters += step
                    end = p
                    route += p
                    if (gap <= MAX_MOVING_GAP_MS) {
                        movingMs += gap
                        movingMeters += step
                    }
                }
            }
            last = p
        }
        finish()
        return walks
    }

    /** A ride shorter than this is a GPS glitch or a detection mistake, not a trip */
    private const val MIN_RIDE_METERS = 300.0

    /** Faster than this between two points is a GPS glitch */
    private const val MAX_SPEED = 70.0

    /**
     * The vehicle rides in [points], oldest first: runs of vehicle points without long gaps. A
     * walking point ends a ride.
     */
    fun rides(points: List<TrackPoint>): List<Walk> {
        val rides = mutableListOf<Walk>()
        var run = mutableListOf<TrackPoint>()

        fun finish() {
            if (run.size >= 2) {
                var meters = 0.0
                var movingMs = 0L
                var movingMeters = 0.0
                run.zipWithNext { a, b ->
                    val gap = b.time - a.time
                    val step = distance(a, b)
                    if (gap > 0 && step / (gap / 1000.0) <= MAX_SPEED) {
                        meters += step
                        if (gap <= MAX_MOVING_GAP_MS) {
                            movingMs += gap
                            movingMeters += step
                        }
                    }
                }
                val s = run.first()
                val e = run.last()
                if (meters >= MIN_RIDE_METERS && e.time - s.time >= MIN_DURATION_MS) {
                    rides += Walk(s.time, e.time, meters, movingMs, movingMeters, true, steps(s, e))
                }
            }
            run = mutableListOf()
        }

        for (p in points.sortedBy { it.time }) {
            val prev = run.lastOrNull()
            if (!p.vehicle || (prev != null && p.time - prev.time > MAX_GAP_MS)) finish()
            if (p.vehicle) run += p
        }
        finish()
        return rides
    }

    /** The distance along [route] counting only moves of [SETTLED_M] or more, see there */
    private fun settled(route: List<TrackPoint>): Double {
        var anchor = route.firstOrNull() ?: return 0.0
        var meters = 0.0
        for (p in route) {
            val step = distance(anchor, p)
            if (step >= SETTLED_M) {
                meters += step
                anchor = p
            }
        }
        return meters
    }

    /**
     * The points the map shows: those of a walk or ride, and those of the last [MAX_GAP_MS],
     * where a walk may be under way. Everything else is GPS drift, or a session the user
     * deleted, and stays off the map.
     */
    fun onMap(points: List<TrackPoint>, now: Long): List<TrackPoint> {
        val sessions = sessions(points)
        return points.filter { p ->
            p.time >= now - MAX_GAP_MS ||
                sessions.any { p.vehicle == it.vehicle && p.time in it.start..it.end }
        }
    }

    /** Walks and rides together, oldest first */
    fun sessions(points: List<TrackPoint>): List<Walk> =
        (find(points) + rides(points)).sortedBy { it.start }

    /** Steps between two points, if both have the counter's total and it didn't restart */
    private fun steps(a: TrackPoint, b: TrackPoint): Int? {
        val from = a.steps ?: return null
        val to = b.steps ?: return null
        return (to - from).takeIf { it >= 0 }
    }

    /**
     * The walking speed in m/s for each [bucketMs] of [walk], from its points in [points]: 0 for
     * a stretch spent standing still. Stretches faster than walking are left out of walks, as in
     * [find]; a ride's speeds are those of its vehicle points.
     */
    fun speeds(points: List<TrackPoint>, walk: Walk, bucketMs: Long = 60_000L): List<Double> {
        if (walk.durationMs <= 0) return emptyList()
        val buckets = ((walk.durationMs + bucketMs - 1) / bucketMs).toInt().coerceAtLeast(1)
        val meters = DoubleArray(buckets)
        val limit = if (walk.vehicle) MAX_SPEED else MAX_WALKING_SPEED
        val inside = points.filter { it.vehicle == walk.vehicle && it.time in walk.start..walk.end }
            .sortedBy { it.time }
        inside.zipWithNext { a, b ->
            val gap = b.time - a.time
            val step = distance(a, b)
            if (gap in 1..MAX_MOVING_GAP_MS && step / (gap / 1000.0) <= limit) {
                val i = ((a.time - walk.start) / bucketMs).toInt().coerceIn(0, buckets - 1)
                meters[i] += step
            }
        }
        return meters.mapIndexed { i, m ->
            // the last bucket may be shorter
            val length = minOf(bucketMs, walk.durationMs - i * bucketMs).coerceAtLeast(1)
            m / (length / 1000.0)
        }
    }

    /** The time of day a walk started, for its name */
    enum class TimeOfDay { MORNING, MIDDAY, AFTERNOON, EVENING, NIGHT }

    fun timeOfDay(hour: Int): TimeOfDay = when (hour) {
        in 5..10 -> TimeOfDay.MORNING
        in 11..13 -> TimeOfDay.MIDDAY
        in 14..16 -> TimeOfDay.AFTERNOON
        in 17..20 -> TimeOfDay.EVENING
        else -> TimeOfDay.NIGHT
    }

    /** Minutes and seconds per km (or mile) at [speed] m/s, such as "12:05"; null when standing */
    fun pace(speed: Double, metersPerUnit: Double = 1000.0): String? {
        if (speed <= 0.0) return null
        val seconds = Math.round(metersPerUnit / speed)
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    /** Distance in meters on the earth's surface (haversine) */
    fun distance(a: TrackPoint, b: TrackPoint): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLon = Math.toRadians(b.lon - a.lon)
        val h = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * asin(sqrt(h))
    }
}
