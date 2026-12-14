package de.j4velin.pedometer.gps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CaloriesTest {

    private val man = Profile(170f, 70f, 22, true)

    @Test
    fun resting() {
        assertEquals(1657.5, man.restingPerDay, 0.01)
        assertEquals(1491.5, man.copy(male = false).restingPerDay, 0.01)
    }

    @Test
    fun walking() {
        assertEquals(35.0, man.walkingKcal(1000.0), 0.01)
    }

    @Test
    fun incompleteProfile() {
        assertFalse(Profile(0f, 70f, 22, true).isValid)
    }
}
