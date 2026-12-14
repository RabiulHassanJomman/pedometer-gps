package de.j4velin.pedometer.ui.overview

import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R

/** The correction of today's steps, directly under the step ring */
@Composable
fun TodayCards(steps: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        SetStepsButton(steps)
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
