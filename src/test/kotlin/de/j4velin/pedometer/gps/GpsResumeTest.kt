package de.j4velin.pedometer.gps

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import de.j4velin.pedometer.AppUpdatedReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** GPS tracking that the user turned on comes back after an app update stopped it */
@RunWith(RobolectricTestRunner::class)
class GpsResumeTest {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun allowLocation() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    private fun startedServices() = generateSequence { shadowOf(app).nextStartedService }.toList()

    private fun appUpdated() =
        AppUpdatedReceiver().onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))

    @Test
    fun trackingTheUserTurnedOnResumesAfterAnUpdate() {
        GpsService.start(app)
        startedServices()
        assertTrue(GpsService.isWanted(app))

        appUpdated()

        assertEquals(1, startedServices().count {
            it.component?.className == GpsService::class.java.name
        })
    }

    @Test
    fun trackingTheUserTurnedOffStaysOff() {
        GpsService.start(app)
        GpsService.stop(app)
        startedServices()
        assertFalse(GpsService.isWanted(app))

        appUpdated()

        assertNull(startedServices().firstOrNull {
            it.component?.className == GpsService::class.java.name
        })
    }

    @Test
    fun neverTurnedOnStaysOff() {
        GpsService.resume(app)
        assertNull(startedServices().firstOrNull {
            it.component?.className == GpsService::class.java.name
        })
    }
}
