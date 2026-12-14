package de.j4velin.pedometer.gps

import android.content.Context
import androidx.core.content.edit
import de.j4velin.pedometer.PedometerApp
import kotlin.math.abs

/** Walking and vehicle distance per day, and what was learned about the stride */
class MotionStore(context: Context) {
    private val prefs = context.getSharedPreferences("motion", Context.MODE_PRIVATE)
    private val settings = PedometerApp.get(context).settings

    fun walk(day: Long) = prefs.getFloat("walk_$day", 0f)
    fun vehicle(day: Long) = prefs.getFloat("veh_$day", 0f)

    fun add(day: Long, delta: Delta) {
        if (delta.walk == 0.0 && delta.vehicle == 0.0) return
        prefs.edit {
            putFloat("walk_$day", maxOf(0f, walk(day) + delta.walk.toFloat()))
            putFloat("veh_$day", maxOf(0f, vehicle(day) + delta.vehicle.toFloat()))
        }
    }

    /** The step length in m, the same value the overview uses for its distance */
    val stride: Double
        get() = settings.stepSize.toDouble() / perMeter

    /** How many walks the stride is based on; starts again after the user sets a step size */
    val samples: Int
        get() = if (abs(prefs.getFloat("learned", -1f) - settings.stepSize) < 0.001f) {
            prefs.getInt("samples", 0)
        } else 0

    fun learn(stride: Double, samples: Int) {
        val size = (stride * perMeter).toFloat()
        settings.stepSize = size
        prefs.edit { putFloat("learned", size).putInt("samples", samples) }
    }

    /** The vehicle detection's limits, as the user's corrections taught them */
    var limits: Limits
        get() = Limits(
            prefs.getFloat("vehicle_speed", Limits.DEFAULT_SPEED.toFloat()).toDouble(),
            prefs.getFloat("vehicle_per_stride", Limits.DEFAULT_PER_STRIDE.toFloat()).toDouble(),
            prefs.getInt("corrections", 0),
        )
        set(value) = prefs.edit {
            putFloat("vehicle_speed", value.vehicleSpeed.toFloat())
            putFloat("vehicle_per_stride", value.perStride.toFloat())
            putInt("corrections", value.corrections)
        }

    private val perMeter: Double get() = if (settings.stepUnit == "cm") 100.0 else 3.28084
}
