package de.j4velin.pedometer.ui.journal

import android.os.Bundle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import de.j4velin.pedometer.gps.Corrections
import de.j4velin.pedometer.gps.TrackStore
import de.j4velin.pedometer.insights.Insights
import de.j4velin.pedometer.insights.Walks
import de.j4velin.pedometer.ui.dashboard.VehicleBlue
import kotlinx.coroutines.launch
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.insights.Dashboard
import de.j4velin.pedometer.insights.DashboardLoader
import de.j4velin.pedometer.insights.Walk
import de.j4velin.pedometer.ui.theme.PedometerTheme
import java.text.NumberFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The journal on its own screen, for links from other screens */
class JournalActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PedometerTheme {
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(R.string.journal)) },
                            navigationIcon = {
                                IconButton(onClick = ::finish) {
                                    Icon(
                                        painterResource(R.drawable.ic_arrow_back),
                                        stringResource(R.string.back)
                                    )
                                }
                            },
                        )
                    },
                ) { padding -> JournalScreen(Modifier.padding(padding)) }
            }
        }
    }

    companion object {
        const val DAYS = 30
        const val WALK_TAG = "walk"
        const val RIDE_TAG = "ride"
    }
}

private class JournalData(val dashboard: Dashboard, val sessions: List<List<Walk>>)

/**
 * The walks and rides of the last 30 days, newest first, grouped by day. A long press on one
 * asks what was wrong with it.
 */
@Composable
fun JournalScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val resumed by lifecycle.currentStateFlow.collectAsState()
    val event by JournalEvents.last.collectAsState()
    val reloads by JournalEvents.reloads.collectAsState()
    var data by remember { mutableStateOf<JournalData?>(null) }
    var fixing by remember { mutableStateOf<Walk?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val isResumed = resumed.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(isResumed, event?.id, reloads) {
        if (!isResumed) return@LaunchedEffect
        data = withContext(Dispatchers.IO) {
            val dashboard = DashboardLoader.load(context, JournalActivity.DAYS)
            val since = dashboard.records.first().start - Walks.MAX_GAP_MS
            val sessions = TrackStore(context).use { Walks.sessions(it.points(since)) }
            JournalData(dashboard, Insights.walksByDay(sessions, dashboard.records.map { it.start }))
        }
    }
    // the last change, once, with an undo for a removal
    LaunchedEffect(event?.id) {
        val e = event ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            context.getString(e.message),
            actionLabel = e.removed?.let { context.getString(R.string.undo) },
            duration = SnackbarDuration.Long,
        )
        JournalEvents.last.value = null
        val removed = e.removed
        if (result == SnackbarResult.ActionPerformed && removed != null) {
            scope.launch {
                withContext(Dispatchers.IO) { Corrections(context.applicationContext).undo(removed) }
                JournalEvents.reloads.value++
            }
        }
    }

    Box(modifier.fillMaxSize()) {
        val loaded = data
        if (loaded != null) {
            val stepsToday = PedometerApp.get(context).accounting.today.value.steps ?: 0
            val figures = loaded.dashboard.figures(stepsToday, System.currentTimeMillis())
            val days = loaded.dashboard.records.indices
                .filter { loaded.dashboard.records[it].recorded || loaded.sessions[it].isNotEmpty() }
                .reversed()
            LazyColumn(Modifier.fillMaxSize()) {
                if (loaded.sessions.all { it.isEmpty() }) {
                    item {
                        Text(
                            stringResource(R.string.no_sessions), Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                days.forEach { i ->
                    val record = loaded.dashboard.records[i]
                    item(key = "day${record.start}") {
                        DayHeader(record.start, figures[i].steps, loaded.dashboard.goal)
                    }
                    items(loaded.sessions[i].reversed(), key = { "${it.start}-${it.vehicle}" }) { walk ->
                        WalkRow(
                            walk, loaded.dashboard.metric,
                            onClick = { context.startActivity(WalkActivity.intent(context, walk)) },
                            onLongClick = { fixing = walk },
                        )
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
    fixing?.let { FixDialog(it, onDismiss = { fixing = null }, onDone = { fixing = null }) }
}

@Composable
private fun DayHeader(start: Long, steps: Int, goal: Int) {
    val context = LocalContext.current
    val label = when {
        DateUtils.isToday(start) -> stringResource(R.string.today)
        DateUtils.isToday(start + DateUtils.DAY_IN_MILLIS) -> stringResource(R.string.yesterday)
        else -> DateFormat.format(
            DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEMMMd"), start
        ).toString()
    }
    Column {
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(
                context.getString(R.string.steps_count, NumberFormat.getInstance().format(steps)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val primary = MaterialTheme.colorScheme.primary
            val track = MaterialTheme.colorScheme.surfaceVariant
            Canvas(Modifier.padding(start = 10.dp).size(20.dp)) {
                val stroke = 3.dp.toPx()
                val arc = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2, stroke / 2)
                drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
                val fraction = if (goal > 0) (steps.toFloat() / goal).coerceIn(0f, 1f) else 0f
                drawArc(
                    primary, -90f, 360f * fraction, false, topLeft, arc,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WalkRow(walk: Walk, metric: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag(if (walk.vehicle) JournalActivity.RIDE_TAG else JournalActivity.WALK_TAG)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                DateFormat.getTimeFormat(context).format(Date(walk.start)),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                walkName(context, walk), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                stringResource(
                    R.string.walk_summary, distance(context, walk.meters, metric),
                    duration(context, walk.durationMs), speed(context, walk.speed, metric)
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val tint = if (walk.vehicle) VehicleBlue else MaterialTheme.colorScheme.primary
        Box(
            Modifier.size(52.dp).background(tint.copy(alpha = 0.15f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (walk.vehicle) R.drawable.ic_car else R.drawable.ic_walk),
                null, tint = tint,
            )
        }
    }
}
