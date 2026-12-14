package de.j4velin.pedometer.gps

import android.Manifest
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.SensorListener
import de.j4velin.pedometer.ui.theme.PedometerTheme
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Starts and stops GPS tracking and shows walking and vehicle distance */
class TrackingActivity : ComponentActivity() {

    private val permissionRequest =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (GpsService.hasPermission(this)) {
                GpsService.start(this)
            } else {
                Toast.makeText(this, R.string.gps_permission, Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PedometerTheme { Surface(Modifier.fillMaxSize()) { Screen() } } }
    }

    private fun toggle(running: Boolean) {
        when {
            running -> GpsService.stop(this)
            !SensorListener.hasPermission(this) ->
                Toast.makeText(this, R.string.permission_activity_recognition, Toast.LENGTH_LONG).show()
            GpsService.hasPermission(this) -> GpsService.start(this)
            else -> permissionRequest.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    @Composable
    private fun Screen() {
        // every update of the service redraws the figures
        val state by GpsService.state.collectAsStateWithLifecycle()
        val store = MotionStore(this)
        val today = PedometerApp.get(this).accounting.today()
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.gps_tracking), style = MaterialTheme.typography.headlineMedium)
            Text(
                stringResource(
                    when {
                        !state.running -> R.string.gps_off
                        state.mode == Mode.VEHICLE -> R.string.gps_vehicle
                        else -> R.string.gps_walking
                    }
                )
            )
            Button(onClick = { toggle(state.running) }) {
                Text(stringResource(if (state.running) R.string.gps_stop else R.string.gps_start))
            }
            Text(stringResource(R.string.gps_stride, store.stride * 100, store.samples))
            val date = Calendar.getInstance().apply { timeInMillis = today }
            repeat(7) {
                val day = date.timeInMillis
                Text(
                    stringResource(
                        R.string.gps_day, DateFormat.getDateInstance().format(Date(day)),
                        store.walk(day) / 1000, store.vehicle(day) / 1000
                    )
                )
                date.add(Calendar.DATE, -1)
            }
        }
    }
}
