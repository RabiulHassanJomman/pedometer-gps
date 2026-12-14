package de.j4velin.pedometer.ui.dashboard

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.gps.ProfileActivity
import de.j4velin.pedometer.gps.digestionKcal
import de.j4velin.pedometer.insights.Dashboard
import de.j4velin.pedometer.insights.DashboardLoader
import de.j4velin.pedometer.insights.DayFigures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The cards under today's figures: the goal streak, the last walk and a card per metric */
@Composable
fun DashboardSections(
    dashboard: Dashboard,
    days: List<DayFigures>,
    stepsToday: Int,
    onStatistics: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<Metric?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(stringResource(R.string.insights))
        GoalCard(days, dashboard.goal) { open = Metric.STEPS }
        LastWalkCard(dashboard.lastWalk, dashboard.metric)

        SectionTitle(stringResource(R.string.trends))
        Metric.entries.forEach { metric ->
            MetricCard(
                metric, days, dashboard.metric, dashboard.goal, dashboard.profile == null
            ) { open = metric }
        }
    }
    open?.let { metric ->
        MetricSheet(metric, days, dashboard, stepsToday, onStatistics) {
            open = null
        }
    }
}

/** A metric over the last 7 or 30 days, with its total and daily average */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MetricSheet(
    metric: Metric,
    week: List<DayFigures>,
    dashboard: Dashboard,
    stepsToday: Int,
    onStatistics: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var month by rememberSaveable { mutableStateOf(false) }
    var monthData by remember { mutableStateOf<Dashboard?>(null) }
    LaunchedEffect(month) {
        if (month && monthData == null) {
            monthData = withContext(Dispatchers.IO) { DashboardLoader.load(context, 30) }
        }
    }
    val days = if (month) {
        monthData?.figures(stepsToday, System.currentTimeMillis()) ?: week
    } else week
    val units = dashboard.metric
    val values = days.map { metric.value(it, units) }
    val withData = values.filterNotNull().filter { it > 0 }

    ModalBottomSheet(onDismissRequest = onClose) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding()
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(metric.title), style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!month, { month = false }, { Text(stringResource(R.string.days_7)) })
                FilterChip(month, { month = true }, { Text(stringResource(R.string.days_30)) })
            }
            val unit = stringResource(metric.unit(units))
            Row {
                if (metric.summable) {
                    SheetFigure(
                        "${metric.format(values.sumOf { it ?: 0.0 })} $unit",
                        stringResource(R.string.total), Modifier.weight(1f)
                    )
                }
                SheetFigure(
                    "${metric.format(withData.takeIf { it.isNotEmpty() }?.average())} $unit",
                    stringResource(
                        if (metric.summable) R.string.per_day_average else R.string.average
                    ),
                    Modifier.weight(1f)
                )
            }
            DayBars(
                values,
                if (month) dayOfMonthLabels(days, 5) else days.map { dayLetter(it.start) },
                metric.color,
                stringResource(metric.title),
                Modifier.fillMaxWidth().height(180.dp),
                target = if (metric == Metric.STEPS && dashboard.goal > 0) {
                    dashboard.goal.toDouble()
                } else null,
            )
            when (metric) {
                Metric.STEPS -> TextButton(onClick = { onClose(); onStatistics() }) {
                    Text(stringResource(R.string.more_statistics))
                }
                Metric.ENERGY -> {
                    val profile = dashboard.profile
                    if (profile != null) {
                        val today = week.last()
                        val passed = ((System.currentTimeMillis() - today.start) / 86_400_000.0)
                            .coerceIn(0.0, 1.0)
                        val resting = profile.restingPerDay * passed
                        val walking = profile.walkingKcal(today.meters)
                        Text(
                            stringResource(
                                R.string.burned_parts, resting,
                                digestionKcal(resting, walking), walking
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = {
                        context.startActivity(Intent(context, ProfileActivity::class.java))
                    }) { Text(stringResource(R.string.edit_profile)) }
                }
                Metric.SPEED -> Text(
                    stringResource(R.string.speed_explain),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun SheetFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            label, style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
