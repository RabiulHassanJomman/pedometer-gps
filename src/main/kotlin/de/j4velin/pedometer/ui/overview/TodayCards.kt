package de.j4velin.pedometer.ui.overview

import android.Manifest
import android.content.Intent
import android.widget.Toast
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.gps.GpsService
import de.j4velin.pedometer.gps.HeatmapActivity
import de.j4velin.pedometer.gps.Mode

/** The correction of today's steps, the switch for GPS tracking and the map */
@Composable
fun TodayCards(steps: Int) {
    val context = LocalContext.current
    val tracking by GpsService.state.collectAsStateWithLifecycle()

    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (GpsService.hasPermission(context)) {
            GpsService.start(context)
        } else {
            Toast.makeText(context, R.string.gps_permission, Toast.LENGTH_LONG).show()
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // directly under the step ring, which it corrects
        SetStepsButton(steps)

        ElevatedCard(
            Modifier.fillMaxWidth(),
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ),
        ) {
            Row(
                Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gps_tracking), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(
                            when {
                                !tracking.running -> R.string.gps_off
                                tracking.mode == Mode.VEHICLE -> R.string.gps_vehicle
                                else -> R.string.gps_walking
                            }
                        ),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Button(onClick = {
                    when {
                        tracking.running -> GpsService.stop(context)
                        GpsService.hasPermission(context) -> GpsService.start(context)
                        else -> permission.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                }) {
                    Text(stringResource(if (tracking.running) R.string.gps_stop else R.string.gps_start))
                }
            }
        }

        OutlinedButton(
            onClick = { context.startActivity(Intent(context, HeatmapActivity::class.java)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.heatmap)) }
    }
}

/** Corrects today's count, for steps taken before the app counted them */
@Composable
private fun SetStepsButton(steps: Int) {
    val accounting = PedometerApp.get(LocalContext.current).accounting
    var input by rememberSaveable { mutableStateOf<String?>(null) }
    TextButton(onClick = { input = steps.toString() }) {
        Text(stringResource(R.string.set_today_steps))
    }
    val text = input ?: return
    val target = text.toIntOrNull()?.takeIf { it in 0..199_999 }
    AlertDialog(
        onDismissRequest = { input = null },
        title = { Text(stringResource(R.string.set_today_steps)) },
        text = {
            OutlinedTextField(
                text, { input = it }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            TextButton(
                enabled = target != null,
                onClick = {
                    target?.let { accounting.setTodaySteps(it) }
                    input = null
                },
            ) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = { input = null }) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}
