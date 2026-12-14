package de.j4velin.pedometer.gps

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TrackStoreTest {

    @Test
    fun storesAndCorrectsPoints() {
        TrackStore(ApplicationProvider.getApplicationContext<Context>()).use {
            it.add(1000, 22.46, 91.97, Mode.WALKING)
            it.add(2000, 22.461, 91.971, Mode.WALKING)
            it.setMode(2000, Mode.VEHICLE)
            assertEquals("[[1000,22.460000,91.970000,0],[2000,22.461000,91.971000,1]]", it.json())
        }
    }
}
