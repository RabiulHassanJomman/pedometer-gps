package de.j4velin.pedometer.ui.journal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.gps.Corrections
import de.j4velin.pedometer.insights.Walk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A change made to a walk or ride, for the journal to show and to offer an undo */
data class JournalEvent(
    val message: Int,
    /** For an undo; null when there is nothing to undo */
    val removed: Corrections.Removed?,
    val id: Long = System.nanoTime(),
)

/** The last change, from any screen; the journal reloads and shows it */
object JournalEvents {
    val last = MutableStateFlow<JournalEvent?>(null)

    /** Counts changes that need no message, such as an undo */
    val reloads = MutableStateFlow(0)
}

object FixTags {
    const val RELABEL = "fixRelabel"
    const val REMOVE = "fixRemove"
}

/**
 * Asks what was wrong with [session]: the other kind (it is relabelled and the detection learns),
 * or nothing to keep (it is removed). Calls [onDone] once the change is saved.
 */
@Composable
fun FixDialog(session: Walk, onDismiss: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    fun run(change: suspend () -> JournalEvent) {
        scope.launch {
            JournalEvents.last.value = withContext(Dispatchers.IO) { change() }
            onDone()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fix_title)) },
        text = {
            Column {
                Option(
                    stringResource(if (session.vehicle) R.string.fix_was_walk else R.string.fix_was_ride),
                    stringResource(R.string.fix_learn),
                    Modifier.testTag(FixTags.RELABEL),
                ) {
                    run {
                        Corrections(context).relabel(session)
                        JournalEvent(
                            if (session.vehicle) R.string.changed_to_walk else R.string.changed_to_ride,
                            null
                        )
                    }
                }
                Option(
                    stringResource(R.string.fix_remove),
                    stringResource(R.string.fix_remove_explain),
                    Modifier.testTag(FixTags.REMOVE),
                ) {
                    run { JournalEvent(R.string.removed, Corrections(context).delete(session)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
private fun Option(title: String, explain: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            explain, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
