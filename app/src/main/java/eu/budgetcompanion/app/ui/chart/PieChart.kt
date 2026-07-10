package eu.budgetcompanion.app.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.ui.format.formatCents

data class PieSlice(val label: String, val valueCents: Long, val color: Color)

/** Computes each slice's sweep angle (degrees) proportional to its share of the total. Empty/zero-total input yields no slices. */
fun computeSweepAngles(slices: List<PieSlice>): List<Float> {
    val total = slices.sumOf { it.valueCents }
    if (total <= 0L) return slices.map { 0f }
    return slices.map { (it.valueCents.toFloat() / total) * 360f }
}

/** Computes each slice's percentage share of the total. Empty/zero-total input yields all zeros. */
fun computeSlicePercentages(slices: List<PieSlice>): List<Double> {
    val total = slices.sumOf { it.valueCents }
    if (total <= 0L) return slices.map { 0.0 }
    return slices.map { (it.valueCents.toDouble() / total) * 100.0 }
}

/** A simple pie chart with a legend; empty or all-zero input renders nothing. */
@Composable
fun PieChart(slices: List<PieSlice>, modifier: Modifier = Modifier) {
    val positiveSlices = slices.filter { it.valueCents > 0 }
    if (positiveSlices.isEmpty()) return
    val sweepAngles = computeSweepAngles(positiveSlices)

    Column(modifier = modifier) {
        Canvas(modifier = Modifier.aspectRatio(1f).padding(8.dp)) {
            var startAngle = -90f
            positiveSlices.forEachIndexed { index, slice ->
                val sweep = sweepAngles[index]
                drawArc(
                    color = slice.color,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = true,
                )
                startAngle += sweep
            }
        }
        Column(modifier = Modifier.padding(top = 8.dp)) {
            positiveSlices.forEach { slice ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 2.dp),
                ) {
                    Box(modifier = Modifier.size(12.dp).background(slice.color))
                    Text(text = slice.label, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/**
 * An expanded pie chart with a richer legend showing both the percentage and the amount per
 * slice; empty or all-zero input renders nothing.
 */
@Composable
fun ExpandedPieChart(slices: List<PieSlice>, modifier: Modifier = Modifier) {
    val positiveSlices = slices.filter { it.valueCents > 0 }
    if (positiveSlices.isEmpty()) return
    val sweepAngles = computeSweepAngles(positiveSlices)
    val percentages = computeSlicePercentages(positiveSlices)

    Column(modifier = modifier) {
        Canvas(modifier = Modifier.aspectRatio(1f).padding(8.dp)) {
            var startAngle = -90f
            positiveSlices.forEachIndexed { index, slice ->
                val sweep = sweepAngles[index]
                drawArc(
                    color = slice.color,
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = true,
                )
                startAngle += sweep
            }
        }
        Column(modifier = Modifier.padding(top = 8.dp)) {
            positiveSlices.forEachIndexed { index, slice ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    Box(modifier = Modifier.size(12.dp).background(slice.color))
                    Text(
                        text = "${slice.label} — ${"%.1f".format(percentages[index])}% (${formatCents(slice.valueCents)})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
