package de.j4velin.pedometer.gps

import de.j4velin.pedometer.insights.Walk
import kotlin.math.max

/**
 * When the [MotionEngine] decides the user is in a vehicle: faster than [vehicleSpeed] while
 * covering more than [perStride] strides of distance for each step counted. Both start at values
 * that suit most people and follow the user's corrections.
 */
data class Limits(
    /** m/s */
    val vehicleSpeed: Double = DEFAULT_SPEED,
    /** meters per counted step, in strides */
    val perStride: Double = DEFAULT_PER_STRIDE,
    /** How many corrections they are based on */
    val corrections: Int = 0,
) {
    /** Back to walking only below this speed */
    val walkSpeed: Double get() = max(MAX_WALK_SPEED, vehicleSpeed + 0.5)

    /** Back to walking only with fewer strides per step than this */
    val walkPerStride: Double get() = perStride * LEAVE_RATIO

    companion object {
        const val DEFAULT_SPEED = 1.8
        const val DEFAULT_PER_STRIDE = 3.5
        private const val MAX_WALK_SPEED = 3.0
        private const val LEAVE_RATIO = 2.3 / 3.5

        private const val MIN_SPEED = 1.2
        private const val MAX_SPEED = 3.0
        private const val MIN_PER_STRIDE = 2.0
        private const val MAX_PER_STRIDE = 6.0

        /** A correction moves a limit this part of the way to where it would have been right */
        private const val RATE = 0.5

        /** A little beyond the corrected session, so that a similar one is caught too */
        private const val MARGIN = 0.1

        /**
         * Learns from the user saying [session] was the other kind: a walk that was a ride, or
         * a ride that was a walk.
         *
         * @param stride the step length in m
         */
        fun learn(limits: Limits, session: Walk, stride: Double): Limits {
            val speed = session.speed
            val perStride = session.steps?.let { steps ->
                if (steps > 0) session.meters / steps / stride else null
            }
            var vehicleSpeed = limits.vehicleSpeed
            var strides = limits.perStride
            if (!session.vehicle) {
                // a ride the detection missed: both limits must let it through
                if (speed > 0 && speed <= vehicleSpeed) {
                    vehicleSpeed += (speed * (1 - MARGIN) - vehicleSpeed) * RATE
                }
                if (perStride != null && perStride <= strides) {
                    strides += (perStride * (1 - MARGIN) - strides) * RATE
                }
            } else {
                // a walk taken for a ride: one limit must stop it; the steps tell best
                if (perStride != null && perStride > strides) {
                    strides += (perStride * (1 + MARGIN) - strides) * RATE
                }
                if (speed > vehicleSpeed && speed < MAX_SPEED) {
                    vehicleSpeed += (speed * (1 + MARGIN) - vehicleSpeed) * RATE
                }
            }
            return Limits(
                vehicleSpeed.coerceIn(MIN_SPEED, MAX_SPEED),
                strides.coerceIn(MIN_PER_STRIDE, MAX_PER_STRIDE),
                limits.corrections + 1,
            )
        }
    }
}
