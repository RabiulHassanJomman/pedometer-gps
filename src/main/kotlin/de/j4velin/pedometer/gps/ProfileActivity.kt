package de.j4velin.pedometer.gps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.ui.theme.PedometerTheme
import kotlin.math.roundToInt

/** Height, weight, age and sex, for the calorie estimate */
class ProfileActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PedometerTheme {
                Surface(Modifier.fillMaxSize()) { ProfileForm(Modifier.safeDrawingPadding(), onSaved = ::finish) }
            }
        }
    }
}

/**
 * The profile's fields and a save button; [onSaved] after saving
 *
 * @param title false where the screen already has it in its top bar
 */
@Composable
fun ProfileForm(modifier: Modifier = Modifier, title: Boolean = true, onSaved: () -> Unit) {
    val store = ProfileStore(LocalContext.current)
    val saved = store.profile
    val inches = saved?.let { (it.heightCm / 2.54f).roundToInt() }
    var feet by rememberSaveable { mutableStateOf(inches?.let { (it / 12).toString() } ?: "") }
    var inch by rememberSaveable { mutableStateOf(inches?.let { (it % 12).toString() } ?: "") }
    var weight by rememberSaveable {
        mutableStateOf(saved?.weightKg?.toString()?.removeSuffix(".0") ?: "")
    }
    var age by rememberSaveable { mutableStateOf(saved?.age?.toString() ?: "") }
    var male by rememberSaveable { mutableStateOf(saved?.male ?: true) }

    val profile = Profile(
        ((feet.toIntOrNull() ?: 0) * 12 + (inch.toIntOrNull() ?: 0)) * 2.54f,
        weight.toFloatOrNull() ?: 0f, age.toIntOrNull() ?: 0, male
    )

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (title) Text(stringResource(R.string.profile), style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Field(feet, R.string.height_feet, Modifier.weight(1f)) { feet = it }
            Field(inch, R.string.height_inches, Modifier.weight(1f)) { inch = it }
        }
        Field(weight, R.string.weight_kg, Modifier.fillMaxWidth(), KeyboardType.Decimal) { weight = it }
        Field(age, R.string.age, Modifier.fillMaxWidth()) { age = it }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilterChip(male, { male = true }, { Text(stringResource(R.string.male)) })
            FilterChip(!male, { male = false }, { Text(stringResource(R.string.female)) })
        }
        Button(
            onClick = {
                store.profile = profile
                onSaved()
            },
            enabled = profile.isValid,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.save)) }
        Text(stringResource(R.string.profile_note), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Field(
    value: String,
    label: Int,
    modifier: Modifier,
    type: KeyboardType = KeyboardType.Number,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value, onChange, modifier, label = { Text(stringResource(label)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
    )
}
