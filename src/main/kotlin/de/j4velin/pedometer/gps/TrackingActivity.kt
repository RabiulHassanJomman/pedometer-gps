package de.j4velin.pedometer.gps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.ui.theme.PedometerTheme
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Walking and vehicle distance of the last seven days, and the stride */
class TrackingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { PedometerTheme { Surface(Modifier.fillMaxSize()) { History() } } }
    }

    @Composable
    private fun History() {
        val store = MotionStore(this)
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.distance_history), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.gps_stride, store.stride * 100, store.samples))
            val date = Calendar.getInstance()
            date.timeInMillis = PedometerApp.get(this@TrackingActivity).accounting.today()
            repeat(7) {
                val day = date.timeInMillis
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            DateFormat.getDateInstance().format(Date(day)),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            stringResource(
                                R.string.gps_day, store.walk(day) / 1000, store.vehicle(day) / 1000
                            )
                        )
                    }
                }
                date.add(Calendar.DATE, -1)
            }
        }
    }
}
