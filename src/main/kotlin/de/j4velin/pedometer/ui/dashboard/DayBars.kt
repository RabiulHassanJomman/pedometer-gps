package de.j4velin.pedometer.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * One bar per day, today last and in full colour, with a label under each bar.
 *
 * @param values null for a day without data, drawn as a small dot
 * @param labels "" for no label under that bar
 * @param target drawn as a dashed line, such as the step goal
 */
@Composable
fun DayBars(
    values: List<Double?>,
    labels: List<String>,
    color: Color,
    description: String,
    modifier: Modifier = Modifier,
    target: Double? = null,
) {
    val measurer = rememberTextMeasurer()
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val lineColor = MaterialTheme.colorScheme.outline
    val empty = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.semantics { contentDescription = description }) {
        if (values.isEmpty()) return@Canvas
        val labelHeight = 18.dp.toPx()
        val chartHeight = size.height - labelHeight
        val slot = size.width / values.size
        val barWidth = (slot * 0.55f).coerceAtMost(14.dp.toPx())
        val max = maxOf(values.maxOf { it ?: 0.0 }, target ?: 0.0).takeIf { it > 0 } ?: 1.0

        target?.let {
            val y = (chartHeight - chartHeight * it / max).toFloat()
            drawLine(
                lineColor, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
            )
        }
        values.forEachIndexed { i, value ->
            val center = slot * i + slot / 2
            val today = i == values.lastIndex
            if (value == null || value <= 0.0) {
                drawCircle(empty, 2.dp.toPx(), Offset(center, chartHeight - 2.dp.toPx()))
            } else {
                val height = (chartHeight * value / max).toFloat().coerceAtLeast(3.dp.toPx())
                drawRoundRect(
                    if (today) color else color.copy(alpha = 0.55f),
                    Offset(center - barWidth / 2, chartHeight - height),
                    Size(barWidth, height),
                    CornerRadius(barWidth / 2),
                )
            }
            val text = labels.getOrNull(i).orEmpty()
            if (text.isNotEmpty()) {
                val style = TextStyle(
                    color = labelColor, fontSize = 11.sp,
                    fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
                )
                val label = measurer.measure(text, style)
                drawText(
                    label,
                    topLeft = Offset(center - label.size.width / 2, chartHeight + 4.dp.toPx())
                )
            }
        }
    }
}
