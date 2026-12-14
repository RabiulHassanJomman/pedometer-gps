package de.j4velin.pedometer.gps

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A GPS position: time in ms (monotonic), degrees, accuracy in m */
data class Fix(val time: Long, val lat: Double, val lon: Double, val accuracy: Float)

enum class Mode { WALKING, VEHICLE }

/**
 * What changed: metres to add to today's totals (negative when a detection is corrected) and
 * step counter steps to take out of today's count (negative gives them back)
 */
data class Delta(val walk: Double = 0.0, val vehicle: Double = 0.0, val discard: Int = 0) {
    operator fun plus(o: Delta) = Delta(walk + o.walk, vehicle + o.vehicle, discard + o.discard)
}

/**
 * Splits movement into walking/running and vehicle travel from GPS fixes and the step counter.
 * The sign of a vehicle is moving fast while covering far more ground per step than the user's
 * stride. The stride is learned from long walks with a good signal, and the thresholds follow it.
 *
 * @param stride step length in m
 * @param samples how many calibration walks [stride] is based on
 */
class MotionEngine(stride: Double, samples: Int = 0, var limits: Limits = Limits()) {

    var stride = stride
        private set
    var samples = samples
        private set
    var mode = Mode.WALKING
        private set

    private class Segment(val time: Long, val duration: Long, val meters: Double, val steps: Int, val walked: Double)

    private val window = ArrayDeque<Segment>()
    private var anchor: Fix? = null
    private var anchorSteps = 0
    private var lastGoodFix: Long? = null
    private var lastMove = 0L
    private var lastSteps: Int? = null
    private var calMeters = 0.0
    private var calSteps = 0

    /** The step counter's last total, if it reported one */
    val steps: Int? get() = lastSteps

    /** The step counter reports [total] steps since boot */
    fun onSteps(time: Long, total: Int): Delta {
        val new = lastSteps?.let { max(total - it, 0) } ?: 0
        lastSteps = total
        if (mode == Mode.VEHICLE) {
            // a long stop without any fix (train station, parking garage): leave vehicle mode
            if (time - (lastGoodFix ?: time) > STOP_TIMEOUT) leaveVehicle()
            else return Delta(discard = new)
        }
        // without GPS, the distance comes from the steps alone
        val good = lastGoodFix
        if (good == null || time - good > SIGNAL_LOST) {
            anchor = null
            window.clear()
            resetCalibration()
            return Delta(walk = new * stride)
        }
        return Delta()
    }

    fun onFix(fix: Fix): Delta {
        if (fix.accuracy > MAX_ACCURACY) return Delta()
        lastGoodFix = fix.time
        val steps = lastSteps ?: 0
        val from = anchor
        if (from == null) {
            setAnchor(fix, steps)
            lastMove = fix.time
            return Delta()
        }
        val meters = distance(from, fix)
        val duration = fix.time - from.time
        val stepped = max(steps - anchorSteps, 0)
        // ignore GPS jitter: move on only after a real displacement
        if (meters < max(MIN_MOVE, fix.accuracy / 2.0)) {
            if (mode == Mode.VEHICLE && fix.time - lastMove > STOP_TIMEOUT) leaveVehicle()
            return Delta()
        }
        // an implausible jump
        if (duration <= 0 || meters / (duration / 1000.0) > MAX_SPEED) {
            setAnchor(fix, steps)
            return Delta()
        }
        setAnchor(fix, steps)
        lastMove = fix.time

        // standing for a while and then moving: don't let the pause lower the speed
        val moving = min(duration, MAX_SEGMENT)
        var walked = 0.0
        var delta = Delta()
        if (mode == Mode.VEHICLE) {
            delta = Delta(vehicle = meters)
        } else if (stepped > 0) {
            walked = meters
            delta = Delta(walk = meters)
        }
        window.addLast(Segment(fix.time, moving, meters, stepped, walked))
        while (window.size > 1 && fix.time - window.first().time + window.first().duration > WINDOW) {
            window.removeFirst()
        }
        val d = window.sumOf { it.meters }
        val s = window.sumOf { it.steps }
        val t = window.sumOf { it.duration } / 1000.0
        val speed = d / t
        val perStep = d / max(s, 1)

        if (mode == Mode.WALKING) {
            if (t >= MIN_EVIDENCE && d >= 30 && speed > limits.vehicleSpeed &&
                perStep > limits.perStride * stride
            ) {
                // the window was the start of the ride: correct what was counted as walking
                val wrong = window.sumOf { it.walked }
                delta += Delta(walk = -wrong, vehicle = d - (delta.vehicle), discard = s)
                mode = Mode.VEHICLE
                window.clear()
                resetCalibration()
            } else {
                calibrate(fix, meters, stepped, speed)
            }
        } else if (s >= 15 && d >= 8 && perStep < limits.walkPerStride * stride &&
            speed < limits.walkSpeed
        ) {
            delta += Delta(walk = d, vehicle = -d, discard = -s)
            leaveVehicle()
        }
        return delta
    }

    private fun calibrate(fix: Fix, meters: Double, steps: Int, speed: Double) {
        if (fix.accuracy > CALIBRATION_ACCURACY || speed !in 0.6..2.5) {
            resetCalibration()
            return
        }
        calMeters += meters
        calSteps += steps
        if (calMeters < CALIBRATION_DISTANCE) return
        val sample = calMeters / max(calSteps, 1)
        // the first walks count more, later ones only nudge the value
        if (sample in 0.35..1.3) {
            stride += (sample - stride) * max(0.1, 1.0 / (samples + 2))
            samples++
        }
        resetCalibration()
    }

    private fun setAnchor(fix: Fix, steps: Int) {
        anchor = fix
        anchorSteps = steps
    }

    private fun leaveVehicle() {
        mode = Mode.WALKING
        window.clear()
    }

    private fun resetCalibration() {
        calMeters = 0.0
        calSteps = 0
    }

    companion object {
        private const val MAX_ACCURACY = 25f
        private const val CALIBRATION_ACCURACY = 12f
        private const val CALIBRATION_DISTANCE = 200.0
        private const val MIN_MOVE = 8.0
        private const val MAX_SPEED = 70.0
        private const val WINDOW = 30_000L
        private const val MAX_SEGMENT = 15_000L
        private const val MIN_EVIDENCE = 12.0
        private const val SIGNAL_LOST = 20_000L
        private const val STOP_TIMEOUT = 180_000L

        /** Great circle distance in m */
        fun distance(a: Fix, b: Fix): Double {
            val dLat = Math.toRadians(b.lat - a.lat)
            val dLon = Math.toRadians(b.lon - a.lon)
            val h = sin(dLat / 2).let { it * it } +
                cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
            return 2 * 6_371_000.0 * asin(sqrt(h))
        }
    }
}
