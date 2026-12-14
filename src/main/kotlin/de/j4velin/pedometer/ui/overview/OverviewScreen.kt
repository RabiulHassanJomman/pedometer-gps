/*
 * Copyright 2026 Thomas Hoffmann
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package de.j4velin.pedometer.ui.overview

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import de.j4velin.pedometer.gps.GpsService
import de.j4velin.pedometer.insights.Dashboard
import de.j4velin.pedometer.insights.DashboardLoader
import de.j4velin.pedometer.ui.dashboard.DashboardSections
import de.j4velin.pedometer.ui.dashboard.DashCard
import de.j4velin.pedometer.ui.dashboard.SummaryRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.j4velin.pedometer.R
import de.j4velin.pedometer.ui.theme.HistoryBlue
import de.j4velin.pedometer.ui.theme.PedometerTheme
import de.j4velin.pedometer.ui.theme.StepsGreen

/** Test tags of the overview's parts */
object OverviewTags {
    const val RING = "ring"
    const val STEPS = "steps"
    const val UNIT = "unit"
    const val AVERAGE = "average"
    const val TOTAL = "total"
    /** The all-time card, which opens the statistics */
    const val BARS = "bars"
}

/**
 * The overview, updating live while resumed.
 *
 * @param onBarsClick opens the statistics
 * @param onNoSensor the device has no step counter and the user closed the explanation
 */
@Composable
fun OverviewScreen(
    viewModel: OverviewViewModel,
    onBarsClick: () -> Unit,
    onNoSensor: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(viewModel) {
        viewModel.resume()
        resumes++
        onPauseOrDispose { viewModel.pause() }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tracking by GpsService.state.collectAsStateWithLifecycle()
    // read anew when shown, and about every half minute while GPS tracking adds to the route
    var dashboard by remember { mutableStateOf<Dashboard?>(null) }
    LaunchedEffect(resumes, tracking.running, tracking.updates / 15, state.goal) {
        dashboard = withContext(Dispatchers.IO) { DashboardLoader.load(context, 7) }
    }
    val days = remember(dashboard, state.stepsToday) {
        dashboard?.figures(state.stepsToday, System.currentTimeMillis())
    }
    Overview(state, viewModel::toggleStepsAndDistance, onBarsClick, modifier) {
        val loaded = dashboard
        if (loaded != null && days != null) {
            SummaryRow(days.last(), loaded.metric)
        }
        TodayCards(state.stepsToday)
        if (loaded != null && days != null) {
            DashboardSections(loaded, days, state.stepsToday, onBarsClick)
        }
    }

    if (state.noSensor) {
        AlertDialog(
            onDismissRequest = onNoSensor,
            confirmButton = {
                TextButton(onClick = onNoSensor) { Text(stringResource(android.R.string.ok)) }
            },
            title = { Text(stringResource(R.string.no_sensor)) },
            text = { Text(stringResource(R.string.no_sensor_explain)) },
        )
    }
}

@Composable
private fun Overview(
    state: OverviewState,
    onRingClick: () -> Unit,
    onBarsClick: () -> Unit,
    modifier: Modifier = Modifier,
    cards: @Composable () -> Unit = {},
) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Ring(state, onRingClick, Modifier.size(220.dp).align(Alignment.CenterHorizontally))
        if (state.goal > 0) {
            Text(
                stringResource(
                    R.string.goal_progress, state.stepsToday * 100 / state.goal, state.goal
                ),
                Modifier.align(Alignment.CenterHorizontally),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        cards()
        AllTime(state, onBarsClick)
        Spacer(Modifier.height(8.dp))
    }
}

/** The average and total since the app counts, as steps or distance like the ring */
@Composable
private fun AllTime(state: OverviewState, onClick: () -> Unit) {
    Column(Modifier.padding(top = 8.dp)) {
        DashCard(
            stringResource(R.string.all_time_title), state.unit,
            Modifier.testTag(OverviewTags.BARS), onClick
        ) {
            Row(Modifier.fillMaxWidth()) {
                Figure(state.average, stringResource(R.string.average), OverviewTags.AVERAGE, Modifier.weight(1f))
                Figure(state.total, stringResource(R.string.total), OverviewTags.TOTAL, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Figure(value: String, label: String, tag: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            value, Modifier.testTag(tag), fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Today's steps or distance in the ring; a click switches between the two */
@Composable
private fun Ring(state: OverviewState, onClick: () -> Unit, modifier: Modifier) {
    Box(modifier.clickable(onClick = onClick).testTag(OverviewTags.RING), Alignment.Center) {
        StepsRing(state.stepsToday, state.goal, Modifier.fillMaxSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                state.today, Modifier.testTag(OverviewTags.STEPS), fontSize = 45.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                state.unit, Modifier.testTag(OverviewTags.UNIT), fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val previewState = OverviewState(
    stepsToday = 2091, goal = 10000, today = "2.091", unit = "Schritte", average = "2.392",
    total = "7.177", bars = listOf(
        Bar("Mo.", 3000f, HistoryBlue, false), Bar("Di.", 11000f, StepsGreen, false),
        Bar("Mi.", 5000f, HistoryBlue, false), Bar("Do.", 86f, HistoryBlue, false),
    )
)

@Preview(showBackground = true, widthDp = 400, heightDp = 700)
@Composable
private fun OverviewPreview() {
    PedometerTheme { Overview(previewState, {}, {}) }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 380, device = "spec:width=800dp,height=380dp,orientation=landscape")
@Composable
private fun OverviewLandscapePreview() {
    PedometerTheme { Overview(previewState, {}, {}) }
}

@Preview(showBackground = true, widthDp = 400, heightDp = 700, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OverviewDarkPreview() {
    PedometerTheme(darkTheme = true) { Overview(previewState, {}, {}) }
}
