package de.j4velin.pedometer.ui.journal

import android.content.Context
import de.j4velin.pedometer.R
import de.j4velin.pedometer.insights.Walk
import de.j4velin.pedometer.insights.Walks
import java.util.Calendar

/** "Morning walk", "Evening ride", by the time the walk or ride started */
fun walkName(context: Context, walk: Walk): String {
    val hour = Calendar.getInstance().apply { timeInMillis = walk.start }.get(Calendar.HOUR_OF_DAY)
    if (walk.vehicle) return context.getString(
        when (Walks.timeOfDay(hour)) {
            Walks.TimeOfDay.MORNING -> R.string.ride_morning
            Walks.TimeOfDay.MIDDAY -> R.string.ride_midday
            Walks.TimeOfDay.AFTERNOON -> R.string.ride_afternoon
            Walks.TimeOfDay.EVENING -> R.string.ride_evening
            Walks.TimeOfDay.NIGHT -> R.string.ride_night
        }
    )
    return context.getString(
        when (Walks.timeOfDay(hour)) {
            Walks.TimeOfDay.MORNING -> R.string.walk_morning
            Walks.TimeOfDay.MIDDAY -> R.string.walk_midday
            Walks.TimeOfDay.AFTERNOON -> R.string.walk_afternoon
            Walks.TimeOfDay.EVENING -> R.string.walk_evening
            Walks.TimeOfDay.NIGHT -> R.string.walk_night
        }
    )
}

/** "1 h 24 min", "15 min" */
fun duration(context: Context, ms: Long): String {
    val minutes = ((ms + 30_000) / 60_000).toInt()
    return if (minutes >= 60) {
        context.getString(R.string.duration_h_min, minutes / 60, minutes % 60)
    } else context.getString(R.string.duration_min, minutes)
}

/** Meters in km or miles, with two decimals */
fun distance(context: Context, meters: Double, metric: Boolean): String = context.getString(
    if (metric) R.string.distance_km else R.string.distance_mi,
    meters / if (metric) 1000.0 else 1609.344
)

/** m/s in km/h or mph, with one decimal */
fun speed(context: Context, speed: Double, metric: Boolean): String = context.getString(
    if (metric) R.string.speed_kmh else R.string.speed_mph,
    speed * if (metric) 3.6 else 2.236936
)
