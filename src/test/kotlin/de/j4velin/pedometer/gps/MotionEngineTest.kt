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

        fun run(seconds: Int, speed: Double, cadence: Double, gps: Boolean = true) = apply {
            repeat(seconds) { i ->
                time += 1000
                x += speed
                steps += cadence
                total += engine.onSteps(time, steps.toInt())
                if (gps && i % 2 == 0) {
                    val lat = 22.46 + (x + random.nextGaussian() * 2) / 111195.0
                    total += engine.onFix(Fix(time, lat, 91.97, 8f))
                }
            }
        }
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
    fun indoorsUsesSteps() {
        assertEquals(135.0, Sim().run(100, 1.3, 1.8, gps = false).total.walk, 5.0)
    }

    @Test
    fun learnsStride() {
        assertTrue(abs(Sim().run(3600, 1.26, 1.8).engine.stride - 0.70) < 0.02)
    }
}
