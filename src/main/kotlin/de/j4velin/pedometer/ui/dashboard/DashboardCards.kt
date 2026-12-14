package de.j4velin.pedometer.ui.dashboard

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.ui.journal.JournalActivity
import de.j4velin.pedometer.ui.journal.WalkActivity
import de.j4velin.pedometer.insights.DayFigures
import de.j4velin.pedometer.insights.Walk
import java.util.Date

/** Test tags of the dashboard's parts */
object DashboardTags {
    const val SUMMARY = "summary"
    const val GOAL = "goal"
    const val LAST_WALK = "lastWalk"
    fun metric(metric: Metric) = "metric_${metric.name}"
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(), Modifier.padding(start = 4.dp, top = 8.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A white card on the cream background, with a title, a subtitle and an arrow if it opens more */
@Composable
fun DashCard(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = CardDefaults.elevatedCardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    )
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    subtitle?.let {
                        Text(
                            it, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onClick != null) {
                    Text(
                        "›", style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
    if (onClick != null) {
        ElevatedCard(onClick, modifier.fillMaxWidth(), colors = colors, content = body)
    } else {
        ElevatedCard(modifier.fillMaxWidth(), colors = colors, content = body)
    }
}

/** Today's energy, distance and vehicle distance in a row under the ring */
@Composable
fun SummaryRow(today: DayFigures, metric: Boolean, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().testTag(DashboardTags.SUMMARY)) {
        listOf(Metric.ENERGY, Metric.DISTANCE, Metric.VEHICLE).forEach { m ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    m.format(m.value(today, metric)), style = MaterialTheme.typography.titleLarge,
                    color = m.color, fontWeight = FontWeight.Bold
                )
                val unit = stringResource(m.unit(metric))
                Text(
                    when (m) {
                        Metric.DISTANCE -> stringResource(R.string.unit_walked, unit)
                        Metric.VEHICLE -> stringResource(R.string.unit_by_vehicle, unit)
                        else -> unit
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A ring per day of the last week, filled up to the goal, with a tick for each day that made it */
@Composable
fun GoalCard(days: List<DayFigures>, goal: Int, onClick: () -> Unit) {
    val reached = days.count { it.goalReached }
    DashCard(
        stringResource(R.string.daily_goal), stringResource(R.string.last_7_days),
        Modifier.testTag(DashboardTags.GOAL), onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "$reached/${days.size}", style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.achieved), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            days.forEachIndexed { i, day ->
                Column(
                    Modifier.width(30.dp), horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (day.goalReached) "✓" else "", Modifier.height(16.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    GoalRing(
                        if (goal > 0) day.steps.toFloat() / goal else 0f,
                        MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.surfaceVariant,
                        Modifier.size(24.dp)
                    )
                    Text(
                        dayLetter(day.start), style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (i == days.lastIndex) FontWeight.Bold else FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalRing(fraction: Float, color: Color, track: Color, modifier: Modifier) {
    Canvas(modifier) {
        val stroke = 3.5.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(
            color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize,
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
    }
}

/** The latest walk found in the GPS route; opens it on the map */
@Composable
fun LastWalkCard(walk: Walk?, metric: Boolean) {
    val context = LocalContext.current
    if (walk == null) {
        DashCard(stringResource(R.string.last_walk), null, Modifier.testTag(DashboardTags.LAST_WALK)) {
            Text(
                stringResource(R.string.no_walk), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }
    DashCard(
        stringResource(R.string.last_walk), walkTime(context, walk.start),
        Modifier.testTag(DashboardTags.LAST_WALK),
        onClick = { context.startActivity(WalkActivity.intent(context, walk)) },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WalkFigure(
                (walk.durationMs / 60_000).toString(), stringResource(R.string.unit_min),
                Modifier.weight(1f)
            )
            val distance = walk.meters / if (metric) 1000.0 else 1609.344
            WalkFigure(
                Metric.DISTANCE.format(distance),
                stringResource(Metric.DISTANCE.unit(metric)), Modifier.weight(1f)
            )
            WalkFigure(
                Metric.SPEED.format(walk.speed * if (metric) 3.6 else 2.236936),
                stringResource(Metric.SPEED.unit(metric)), Modifier.weight(1f)
            )
        }
        TextButton(
            onClick = { context.startActivity(Intent(context, JournalActivity::class.java)) },
            Modifier.offset(x = (-12).dp),
        ) { Text(stringResource(R.string.all_walks)) }
    }
}

@Composable
private fun WalkFigure(value: String, unit: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.tertiary
        )
        Text(
            unit, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** "Mon, Dec 14 · 2:16 PM" */
fun walkTime(context: Context, time: Long): String {
    val date = DateFormat.format(
        DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEMMMd"), time
    )
    return "$date · ${DateFormat.getTimeFormat(context).format(Date(time))}"
}

/** A metric's value today and a bar for each of the last days */
@Composable
fun MetricCard(
    metric: Metric,
    days: List<DayFigures>,
    unitsMetric: Boolean,
    goal: Int,
    noProfile: Boolean,
    onClick: () -> Unit,
) {
    val color = metric.color
    DashCard(
        stringResource(metric.title), stringResource(R.string.last_7_days),
        Modifier.testTag(DashboardTags.metric(metric)), onClick
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (metric == Metric.ENERGY && noProfile) {
                    Text(
                        stringResource(R.string.profile_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val today = days.last()
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            metric.format(metric.value(today, unitsMetric)),
                            style = MaterialTheme.typography.headlineSmall,
                            color = color, fontWeight = FontWeight.Bold
                        )
                        Text(
                            " " + stringResource(metric.unit(unitsMetric)),
                            Modifier.padding(bottom = 3.dp),
                            style = MaterialTheme.typography.bodySmall, color = color
                        )
                    }
                    Text(
                        stringResource(R.string.today), style = MaterialTheme.typography.bodySmall,
                        color = color
                    )
                }
            }
            if (!(metric == Metric.ENERGY && noProfile)) {
                DayBars(
                    days.map { metric.value(it, unitsMetric) },
                    days.map { dayLetter(it.start) },
                    color,
                    stringResource(metric.title),
                    Modifier.width(170.dp).height(72.dp),
                    target = if (metric == Metric.STEPS && goal > 0) goal.toDouble() else null,
                )
            }
        }
    }
}
