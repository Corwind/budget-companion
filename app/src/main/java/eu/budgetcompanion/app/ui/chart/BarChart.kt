package eu.budgetcompanion.app.ui.chart

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberBottom
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberStart
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.fill
import com.patrykandpatrick.vico.core.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.core.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.core.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.core.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.core.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.core.cartesian.data.columnSeries
import com.patrykandpatrick.vico.core.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.core.common.component.LineComponent
import com.patrykandpatrick.vico.core.common.data.ExtraStore

/** One bar in a [BarChart]: its x-axis label, value, and fill color. */
data class BarEntry(val label: String, val value: Float, val color: Color)

/**
 * A column chart where each bar in [entries] is colored with its own [BarEntry.color] and labeled
 * with [BarEntry.label] on the bottom axis. Empty input renders nothing.
 */
@Composable
fun BarChart(entries: List<BarEntry>, modifier: Modifier = Modifier) {
    if (entries.isEmpty()) return
    val modelProducer = remember { CartesianChartModelProducer() }
    LaunchedEffect(entries) {
        modelProducer.runTransaction {
            columnSeries { series(entries.map { it.value }) }
        }
    }

    val columnComponents = entries.map { entry ->
        rememberLineComponent(fill = fill(entry.color), thickness = 16.dp)
    }
    val columnProvider = remember(columnComponents) {
        object : ColumnCartesianLayer.ColumnProvider {
            override fun getColumn(
                entry: ColumnCartesianLayerModel.Entry,
                seriesIndex: Int,
                extraStore: ExtraStore,
            ): LineComponent = columnComponents.getOrElse(entry.x.toInt()) { columnComponents.last() }

            override fun getWidestSeriesColumn(seriesIndex: Int, extraStore: ExtraStore): LineComponent =
                columnComponents.first()
        }
    }

    val labels = entries.map { it.label }
    val bottomValueFormatter = remember(labels) {
        // Vico's axis width-measurement pass can probe x-values outside the actual bar range (more
        // likely to land out of range the fewer bars there are) and throws IllegalStateException if
        // the formatter ever returns an empty string for one — fall back to the last real label
        // rather than "" (labels is never empty here: BarChart already returned early otherwise).
        CartesianValueFormatter { _, value, _ -> labels.getOrNull(value.toInt()) ?: labels.last() }
    }

    CartesianChartHost(
        chart = rememberCartesianChart(
            rememberColumnCartesianLayer(columnProvider = columnProvider),
            startAxis = VerticalAxis.rememberStart(),
            bottomAxis = HorizontalAxis.rememberBottom(valueFormatter = bottomValueFormatter),
        ),
        modelProducer = modelProducer,
        modifier = modifier,
    )
}

private val EXPANDED_BAR_MIN_WIDTH_DP = 72.dp

/**
 * An expanded, horizontally scrollable variant of [BarChart] that reserves a fixed minimum width
 * per bar so that a large number of [entries] spreads out instead of squeezing bars together.
 * Empty input renders nothing.
 */
@Composable
fun ExpandedBarChart(entries: List<BarEntry>, modifier: Modifier = Modifier) {
    if (entries.isEmpty()) return
    val chartWidth = EXPANDED_BAR_MIN_WIDTH_DP * entries.size

    BarChart(
        entries = entries,
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .width(chartWidth),
    )
}
