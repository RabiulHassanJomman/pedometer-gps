package de.j4velin.pedometer.gps

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementGateTest {

    private val gate = MovementGate()

    @Test
    fun driftWithoutStepsIsNoMovement() {
        gate.onSteps(0, 100)
        gate.onSteps(1000, 100)
        assertFalse(gate.moving(2000, 0.3f, false))
        assertFalse(gate.moving(4000, null, false))
        // a single jump in speed is not a ride
        assertFalse(gate.moving(6000, 6f, false))
        assertFalse(gate.moving(8000, 0f, false))
    }

    @Test
    fun stepsMakeItMovementForAWhile() {
        gate.onSteps(0, 100)
        gate.onSteps(1000, 102)
        assertTrue(gate.moving(2000, 1.2f, false))
        assertFalse(gate.moving(30_000, 1.2f, false))
    }

    @Test
    fun aRideNeedsNoSteps() {
        assertFalse(gate.moving(0, 5f, false))
        assertFalse(gate.moving(2000, 5f, false))
        assertTrue(gate.moving(4000, 5f, false))
        assertTrue(gate.moving(6000, 2f, true))
    }
}
