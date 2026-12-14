package de.j4velin.pedometer.ui.journal

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.gps.HeatmapActivity
import de.j4velin.pedometer.gps.MotionStore
import de.j4velin.pedometer.gps.ProfileStore
import de.j4velin.pedometer.gps.TrackStore
import de.j4velin.pedometer.insights.Walk
import de.j4velin.pedometer.insights.Walks
import de.j4velin.pedometer.ui.theme.PedometerTheme
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One walk: its times, distance, estimated steps, energy, pace and its speed over time */
class WalkActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val walk = Walk(
            intent.getLongExtra(START, 0), intent.getLongExtra(END, 0),
            intent.getDoubleExtra(METERS, 0.0), intent.getLongExtra(MOVING_MS, 0),
            intent.getDoubleExtra(MOVING_METERS, 0.0),
            intent.getBooleanExtra(VEHICLE, false),
            intent.getIntExtra(STEPS, -1).takeIf { it >= 0 },
        )
        setContent { PedometerTheme { WalkScreen(walk, onBack = ::finish) } }
    }

    companion object {
        private const val START = "start"
        private const val END = "end"
        private const val METERS = "meters"
        private const val MOVING_MS = "movingMs"
        private const val MOVING_METERS = "movingMeters"
        private const val VEHICLE = "vehicle"
        private const val STEPS = "steps"
        const val CHART_TAG = "speedChart"
        const val DELETE_TAG = "delete"

        fun intent(context: Context, walk: Walk): Intent =
            Intent(context, WalkActivity::class.java)
                .putExtra(START, walk.start).putExtra(END, walk.end)
                .putExtra(METERS, walk.meters).putExtra(MOVING_MS, walk.movingMs)
                .putExtra(MOVING_METERS, walk.movingMeters)
                .putExtra(VEHICLE, walk.vehicle).putExtra(STEPS, walk.steps ?: -1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalkScreen(walk: Walk, onBack: () -> Unit) {
    val context = LocalContext.current
    val metric = PedometerApp.get(context).settings.stepUnit == "cm"
    val stride = remember { MotionStore(context).stride }
    val profile = remember { ProfileStore(context).profile }
    var speeds by remember { mutableStateOf<List<Double>?>(null) }
    var fixing by remember { mutableStateOf(false) }
    LaunchedEffect(walk) {
        speeds = withContext(Dispatchers.IO) {
            TrackStore(context).use { Walks.speeds(it.points(walk.start), walk) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { fixing = true }, Modifier.testTag(WalkActivity.DELETE_TAG)) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text(walkName(context, walk), style = MaterialTheme.typography.headlineMedium)
                Text(
                    DateUtils.formatDateRange(
                        context, walk.start, walk.end,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (!walk.vehicle) BigFigure(
                    walk.steps?.let { NumberFormat.getInstance().format(it) }
                        ?: ("≈ " + NumberFormat.getInstance().format((walk.meters / stride).roundToInt())),
                    stringResource(R.string.unit_steps)
                )
                BigFigure(
                    distance(context, walk.meters, metric).substringBefore(' '),
                    stringResource(if (metric) R.string.unit_km else R.string.unit_mi)
                )
            }

            Column {
                val perUnit = if (metric) 1000.0 else 1609.344
                Line(stringResource(R.string.moving_time), duration(context, walk.movingMs))
                Line(stringResource(R.string.total_time), duration(context, walk.durationMs))
                Line(stringResource(R.string.distance), distance(context, walk.meters, metric))
                if (profile != null && !walk.vehicle) {
                    Line(
                        stringResource(R.string.energy_walking),
                        stringResource(R.string.kcal_amount, profile.walkingKcal(walk.meters))
                    )
                }
                if (!walk.vehicle) Line(
                    stringResource(R.string.average_pace),
                    Walks.pace(walk.speed, perUnit)?.let {
                        stringResource(if (metric) R.string.pace_km else R.string.pace_mi, it)
                    } ?: "–"
                )
                Line(stringResource(R.string.average_speed), speed(context, walk.speed, metric))
                val top = speeds?.maxOrNull()
                if (walk.vehicle && top != null) {
                    Line(stringResource(R.string.top_speed), speed(context, top, metric))
                }
            }

            Text(stringResource(R.string.speed_over_time), style = MaterialTheme.typography.titleMedium)
            speeds?.let {
                SpeedChart(
                    it.map { s -> s * if (metric) 3.6 else 2.236936 }, walk.durationMs,
                    stringResource(if (metric) R.string.unit_kmh else R.string.unit_mph),
                    Modifier.fillMaxWidth().height(180.dp)
                )
            }
            Text(
                stringResource(if (walk.vehicle) R.string.ride_note else R.string.walk_note), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { context.startActivity(HeatmapActivity.forWalk(context, walk)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.show_on_map)) }
        }
    }
    if (fixing) FixDialog(walk, onDismiss = { fixing = false }, onDone = onBack)
}

@Composable
private fun BigFigure(value: String, unit: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(unit, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Line(label: String, value: String) {
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(
                value, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        HorizontalDivider()
    }
}

/** Speed per minute as a line with a soft fill, time below and the top speed on the right */
@Composable
private fun SpeedChart(values: List<Double>, durationMs: Long, unit: String, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val labelStyle = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
    val measurer = rememberTextMeasurer()
    val context = LocalContext.current
    Canvas(
        modifier.testTag(WalkActivity.CHART_TAG).semantics {
            contentDescription = values.joinToString { "%.1f".format(it) }
        }
    ) {
        if (values.isEmpty()) return@Canvas
        val labelWidth = 56.dp.toPx()
        val labelHeight = 20.dp.toPx()
        val w = size.width - labelWidth
        val h = size.height - labelHeight
        val top = values.max().takeIf { it > 0 } ?: 1.0
        // round the top line up to a whole number
        val max = kotlin.math.ceil(top)

        listOf(0.0, max / 2, max).forEach { v ->
            val y = (h - h * v / max).toFloat()
            drawLine(grid, Offset(0f, y), Offset(w, y), 1.dp.toPx())
            val text = measurer.measure("%.0f %s".format(v, unit), labelStyle)
            drawText(text, topLeft = Offset(w + 6.dp.toPx(), y - text.size.height / 2))
        }

        fun x(i: Int) = if (values.size == 1) w / 2 else w * i / (values.size - 1)
        fun y(v: Double) = (h - h * v / max).toFloat()
        val line = Path().apply {
            values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(x(values.lastIndex), h)
            lineTo(x(0), h)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.3f), color.copy(alpha = 0f))))
        drawPath(line, color, style = Stroke(2.5.dp.toPx()))

        listOf(0L, durationMs / 2, durationMs).forEachIndexed { i, ms ->
            val text = measurer.measure(duration(context, ms), labelStyle)
            val cx = w * i / 2
            val left = (cx - text.size.width / 2).coerceIn(0f, w - text.size.width)
            drawText(text, topLeft = Offset(left, h + 4.dp.toPx()))
        }
    }
}
