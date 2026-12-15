package de.j4velin.pedometer.gps

import de.j4velin.pedometer.insights.Walk
import org.junit.Assert.assertEquals
import org.junit.Test

/** The vehicle detection learns from the user's corrections */
class LimitsTest {

    private val stride = 0.75

    /** [meters] in [seconds], with [steps] counted */
    private fun session(meters: Double, seconds: Long, steps: Int?, vehicle: Boolean) =
        Walk(0, seconds * 1000, meters, vehicle = vehicle, steps = steps)

    @Test
    fun aMissedRideLowersBothLimits() {
        // 1.5 m/s, 2 strides per step: below both limits
        val learned = Limits.learn(Limits(), session(900.0, 600, 600, vehicle = false), stride)
        assertEquals("halfway from 1.8 to 1.35", 1.575, learned.vehicleSpeed, 0.001)
        assertEquals("halfway from 3.5 to 1.8", 2.65, learned.perStride, 0.001)
        assertEquals(1, learned.corrections)
    }

    @Test
    fun aWalkTakenForARideRaisesTheLimitsItPassed() {
        // 2.2 m/s with few steps counted: 4 strides per step
        val learned = Limits.learn(Limits(), session(1320.0, 600, 440, vehicle = true), stride)
        assertEquals("halfway from 1.8 to 2.42", 2.11, learned.vehicleSpeed, 0.001)
        assertEquals("halfway from 3.5 to 4.4", 3.95, learned.perStride, 0.001)
    }

    @Test
    fun withoutStepsOnlyTheSpeedIsLearned() {
        val learned = Limits.learn(Limits(), session(900.0, 600, null, vehicle = false), stride)
        assertEquals(1.575, learned.vehicleSpeed, 0.001)
        assertEquals(Limits.DEFAULT_PER_STRIDE, learned.perStride, 0.0)
    }

    @Test
    fun aFastRideSaidToBeAWalkDoesNotMoveTheSpeedBeyondRunning() {
        // 8 m/s is no walk: the speed can't tell it apart, so only the steps count
        val learned = Limits.learn(Limits(), session(4800.0, 600, null, vehicle = true), stride)
        assertEquals(Limits.DEFAULT_SPEED, learned.vehicleSpeed, 0.0)
    }

    @Test
    fun manyCorrectionsStayWithinSensibleLimits() {
        var limits = Limits()
        repeat(20) { limits = Limits.learn(limits, session(300.0, 600, 400, vehicle = false), stride) }
        assertEquals(1.2, limits.vehicleSpeed, 0.0)
        assertEquals(2.0, limits.perStride, 0.0)
        assertEquals(20, limits.corrections)
    }

    @Test
    fun theEngineUsesWhatWasLearned() {
        // a rickshaw in traffic at 1.6 m/s, no steps: slower than the default limit
        fun ride(limits: Limits): Mode {
            val engine = MotionEngine(stride, limits = limits)
            var lat = 22.46
            for (t in 0..300 step 2) {
                engine.onSteps(t * 1000L, 1000)
                lat += 3.2 / 111195.0
                engine.onFix(Fix(t * 1000L, lat, 91.97, 8f, 1.6f))
            }
            return engine.mode
        }
        assertEquals(Mode.WALKING, ride(Limits()))
        assertEquals(Mode.VEHICLE, ride(Limits(vehicleSpeed = 1.4)))
    }
}
