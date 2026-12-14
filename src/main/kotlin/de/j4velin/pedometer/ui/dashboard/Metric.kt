package de.j4velin.pedometer.ui.dashboard

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import de.j4velin.pedometer.R
import de.j4velin.pedometer.insights.DayFigures
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The figures with a card of their own, each with a bar per day */
enum class Metric(@param:StringRes val title: Int, val summable: Boolean) {
    STEPS(R.string.steps_title, true),
    DISTANCE(R.string.distance, true),
    ENERGY(R.string.energy, true),
    SPEED(R.string.walking_speed, false),
    VEHICLE(R.string.vehicle, true);

    /** The day's value in the unit it is shown in, or null if there is none */
    fun value(day: DayFigures, metric: Boolean): Double? = when (this) {
        STEPS -> day.steps.toDouble()
        DISTANCE -> day.meters / if (metric) 1000.0 else 1609.344
        ENERGY -> day.kcal
        SPEED -> day.speed?.let { it * if (metric) 3.6 else 2.236936 }
        VEHICLE -> day.vehicleMeters / if (metric) 1000.0 else 1609.344
    }

    fun format(value: Double?): String {
        if (value == null) return "–"
        val f = NumberFormat.getInstance()
        f.maximumFractionDigits = when (this) {
            STEPS, ENERGY -> 0
            SPEED -> 1
            DISTANCE, VEHICLE -> 2
        }
        f.minimumFractionDigits = f.maximumFractionDigits
        return f.format(value)
    }

    @StringRes
    fun unit(metric: Boolean): Int = when (this) {
        STEPS -> R.string.unit_steps
        DISTANCE, VEHICLE -> if (metric) R.string.unit_km else R.string.unit_mi
        ENERGY -> R.string.unit_kcal
        SPEED -> if (metric) R.string.unit_kmh else R.string.unit_mph
    }

    val color: Color
        @Composable get() = when (this) {
            STEPS -> MaterialTheme.colorScheme.primary
            DISTANCE -> MaterialTheme.colorScheme.tertiary
            ENERGY -> EnergyOrange
            SPEED -> SpeedTeal
            VEHICLE -> VehicleBlue
        }
}

val EnergyOrange = Color(0xFFE07B1F)
val SpeedTeal = Color(0xFF0099CC)
/** The vehicle routes on the map have the same colour */
val VehicleBlue = Color(0xFF1F4FD8)

/** The first letter of the weekday: "M", "T" */
fun dayLetter(start: Long): String =
    SimpleDateFormat("EEEEE", Locale.getDefault()).format(Date(start))

/** The day of the month, every [every]th day and today, for the longer charts */
fun dayOfMonthLabels(days: List<DayFigures>, every: Int): List<String> {
    val format = SimpleDateFormat("d", Locale.getDefault())
    return days.mapIndexed { i, day ->
        if (i == days.lastIndex || (days.lastIndex - i) % every == 0) format.format(Date(day.start)) else ""
    }
}
