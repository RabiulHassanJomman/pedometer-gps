package de.j4velin.pedometer.gps

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.insights.Walks
import de.j4velin.pedometer.util.Util
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Deleting a walk or ride, undoing that, and saying it was the other kind */
@RunWith(RobolectricTestRunner::class)
class CorrectionsTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val start = 1_800_000_000_000L
    private val day get() = PedometerApp.get(app).database.dayNear(Util.getToday(start))

    /** A 5 minute walk of about 333 m, counted in the day's walking distance too */
    private fun givenWalk() {
        TrackStore(app).use { store ->
            repeat(31) {
                store.add(start + it * 10_000L, 23.76 + it * 0.0001, 90.43, Mode.WALKING, 5000 + it * 10)
            }
        }
        MotionStore(app).add(day, Delta(walk = 400.0))
    }

    private fun sessions() = TrackStore(app).use { Walks.sessions(it.points(0)) }

    @Test
    fun deleteAndUndo() {
        givenWalk()
        val walk = sessions().single()
        val corrections = Corrections(app)

        val removed = corrections.delete(walk)
        assertTrue(sessions().isEmpty())
        assertEquals(400 - 333.6, MotionStore(app).walk(day).toDouble(), 1.0)

        corrections.undo(removed)
        assertEquals(walk, sessions().single())
        assertEquals(400.0, MotionStore(app).walk(day).toDouble(), 1.0)
    }

    @Test
    fun aWalkThatWasARide() {
        givenWalk()
        val walk = sessions().single()

        val ride = Corrections(app).relabel(walk)

        assertTrue(ride.vehicle)
        assertTrue("now a ride", sessions().single().vehicle)
        val motion = MotionStore(app)
        assertEquals(400 - 333.6, motion.walk(day).toDouble(), 1.0)
        assertEquals(333.6, motion.vehicle(day).toDouble(), 1.0)
        assertEquals(1, motion.limits.corrections)
        assertTrue("the speed limit came down", motion.limits.vehicleSpeed < Limits.DEFAULT_SPEED)
    }
}
