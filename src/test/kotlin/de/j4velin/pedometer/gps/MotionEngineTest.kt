package de.j4velin.pedometer.gps

import java.util.Random
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Simulated trips: one step counter value per second, a noisy GPS fix every other second */
class MotionEngineTest {

    private class Sim {
        val engine = MotionEngine(0.75)
        private var time = 0L
        private var x = 0.0
        private var steps = 1000.0
        private val random = Random(1)
        var total = Delta()
        private var driftX = 0.0
        private var driftY = 0.0

        /**
         * @param drift how far (m) the GPS wanders from the true place, as it does indoors: the
         * error drifts slowly rather than jumping around a fixed point
         * @param jumpEvery every so many fixes, one bad fix lands 80 m away
         */
        fun run(
            seconds: Int, speed: Double, cadence: Double, gps: Boolean = true, drift: Double = 0.0,
            accuracy: Float = 8f, jumpEvery: Int = 0, measuresSpeed: Boolean = true
        ) = apply {
            repeat(seconds) { i ->
                time += 1000
                x += speed
                steps += cadence
                total += engine.onSteps(time, steps.toInt())
                if (gps && i % 2 == 0) {
                    driftX = driftX * 0.9 + random.nextGaussian() * drift * 0.45
                    driftY = driftY * 0.9 + random.nextGaussian() * drift * 0.45
                    val jump = if (jumpEvery > 0 && (i / 2) % jumpEvery == jumpEvery - 1) 80.0 else 0.0
                    val lat = 22.46 + (x + driftX + jump + random.nextGaussian() * 2) / 111195.0
                    val lon = 91.97 + driftY / 103000.0
                    // the Doppler speed is close to the true one, even when the position is not
                    val measured = if (measuresSpeed) abs(speed + random.nextGaussian() * 0.15).toFloat() else null
                    total += engine.onFix(Fix(time, lat, lon, accuracy, measured))
                }
            }
        }

        /** A few steps at once, like getting up from a chair */
        fun shuffle(count: Int) = apply { steps += count }
    }

    @Test
    fun walking() {
        val sim = Sim().run(600, 1.35, 1.8)
        assertEquals(810.0, sim.total.walk, 90.0)
        assertEquals(0.0, sim.total.vehicle, 0.0)
    }

    @Test
    fun runningIsNotAVehicle() {
        assertEquals(Mode.WALKING, Sim().run(600, 3.0, 2.8).engine.mode)
    }

    @Test
    fun bus() {
        val sim = Sim().run(300, 10.0, 0.2)
        assertEquals(3000.0, sim.total.vehicle, 150.0)
        assertTrue(sim.total.walk < 100 && sim.total.discard > 45)
    }

    @Test
    fun rickshawThenWalk() {
        val sim = Sim().run(300, 2.5, 0.0).run(200, 1.3, 1.8)
        assertEquals(Mode.WALKING, sim.engine.mode)
        assertEquals(750.0, sim.total.vehicle, 100.0)
        assertEquals(260.0, sim.total.walk, 60.0)
    }

    @Test
    fun standingStill() {
        assertEquals(Delta(), Sim().run(600, 0.0, 0.0).total)
    }

    @Test
    fun gpsWanderingWhileStillIsNoMovement() {
        val sim = Sim().run(1800, 0.0, 0.0, drift = 25.0, accuracy = 22f)
        assertEquals(Delta(), sim.total)
        assertEquals(Mode.WALKING, sim.engine.mode)
    }

    @Test
    fun aBadFixIsNoRide() {
        val sim = Sim().run(1800, 0.0, 0.0, drift = 10.0, accuracy = 20f, jumpEvery = 30)
        assertEquals(Delta(), sim.total)
        assertEquals(Mode.WALKING, sim.engine.mode)
    }

    @Test
    fun withoutAMeasuredSpeedTheGpsMustGoFar() {
        // as much wandering as an accuracy of 20 m means, but no speed to tell
        val sim = Sim().run(1800, 0.0, 0.0, drift = 13.0, accuracy = 20f, measuresSpeed = false)
        assertEquals(Delta(), sim.total)
    }

    @Test
    fun busWithoutAMeasuredSpeed() {
        assertEquals(3000.0, Sim().run(300, 10.0, 0.2, measuresSpeed = false).total.vehicle, 150.0)
    }

    @Test
    fun shiftingInAChairIsNoWalk() {
        val sim = Sim()
        repeat(30) { sim.run(60, 0.0, 0.0, drift = 25.0, accuracy = 22f).shuffle(2) }
        assertEquals(0.0, sim.total.walk, 0.0)
        assertEquals(0.0, sim.total.vehicle, 0.0)
    }

    @Test
    fun sittingAfterARideAddsNothing() {
        val ride = Sim().run(300, 10.0, 0.0)
        val after = ride.total
        ride.run(1200, 0.0, 0.0, drift = 25.0, accuracy = 22f)
        assertEquals(after.vehicle, ride.total.vehicle, 0.0)
        assertEquals(after.walk, ride.total.walk, 0.0)
    }

    @Test
    fun indoorsUsesSteps() {
        assertEquals(135.0, Sim().run(100, 1.3, 1.8, gps = false).total.walk, 5.0)
    }

    @Test
    fun learnsStride() {
        assertTrue(abs(Sim().run(3600, 1.26, 1.8).engine.stride - 0.70) < 0.02)
    }
}
