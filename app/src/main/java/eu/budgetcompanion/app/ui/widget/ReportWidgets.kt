package eu.budgetcompanion.app.ui.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.ui.chart.BarChart
import eu.budgetcompanion.app.ui.chart.BarEntry
import eu.budgetcompanion.app.ui.chart.PieChart
import eu.budgetcompanion.app.ui.chart.PieSlice
import eu.budgetcompanion.app.ui.format.formatCents

private val NEEDS_COLOR = Color(0xFF4CAF50)
private val WANTS_COLOR = Color(0xFFFF9800)
private val UNTAGGED_COLOR = Color(0xFF9E9E9E)

private fun parseColor(hex: String): Color = Color(hex.toColorInt())

/** Maps a category breakdown to pie slices, shared by [PieCategoryWidget] and its expanded view. */
fun categoryPieSlices(categoryBreakdown: List<CategorySpending>): List<PieSlice> =
    categoryBreakdown.map { PieSlice(it.categoryName, it.totalCents, parseColor(it.categoryColor)) }

/** Maps a category breakdown to bar entries, shared by [BarCategoryWidget] and its expanded view. */
fun categoryBarEntries(categoryBreakdown: List<CategorySpending>): List<BarEntry> =
    categoryBreakdown.map { BarEntry(it.categoryName, it.totalCents / 100f, parseColor(it.categoryColor)) }

/** Maps a needs/wants breakdown to pie slices, shared by [NeedsWantsChartWidget] and its expanded view. */
fun needsWantsPieSlices(breakdown: NeedsWantsBreakdown): List<PieSlice> = listOf(
    PieSlice("Needs", breakdown.needsCents, NEEDS_COLOR),
    PieSlice("Wants", breakdown.wantsCents, WANTS_COLOR),
    PieSlice("Untagged", breakdown.untaggedCents, UNTAGGED_COLOR),
)

@Composable
fun PieCategoryWidget(categoryBreakdown: List<CategorySpending>) {
    WidgetTitle("Spending by category")
    if (categoryBreakdown.isEmpty()) {
        Text("No categorized transactions yet.")
        return
    }
    PieChart(
        slices = categoryPieSlices(categoryBreakdown),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun BarCategoryWidget(categoryBreakdown: List<CategorySpending>) {
    WidgetTitle("Spending by category")
    if (categoryBreakdown.isEmpty()) {
        Text("No categorized transactions yet.")
        return
    }
    BarChart(
        entries = categoryBarEntries(categoryBreakdown),
        modifier = Modifier.fillMaxWidth().height(200.dp),
    )
}

@Composable
fun NeedsWantsChartWidget(breakdown: NeedsWantsBreakdown?) {
    WidgetTitle("Needs vs. wants")
    if (breakdown == null || (breakdown.needsCents == 0L && breakdown.wantsCents == 0L && breakdown.untaggedCents == 0L)) {
        Text("No data yet.")
        return
    }
    PieChart(
        slices = needsWantsPieSlices(breakdown),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
fun TextNeedsWantsWidget(breakdown: NeedsWantsBreakdown?) {
    WidgetTitle("Needs vs. wants")
    if (breakdown == null) {
        Text("No data yet.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LabelValueRow("Needs", formatCents(breakdown.needsCents))
        LabelValueRow("Wants", formatCents(breakdown.wantsCents))
        LabelValueRow("Untagged", formatCents(breakdown.untaggedCents))
    }
}

@Composable
fun TextCategoriesWidget(categoryBreakdown: List<CategorySpending>) {
    WidgetTitle("Categories")
    if (categoryBreakdown.isEmpty()) {
        Text("No categorized transactions yet.")
        return
    }
    Column {
        categoryBreakdown.forEach { spending ->
            LabelValueRow(spending.categoryName, formatCents(spending.totalCents))
        }
    }
}

@Composable
fun TextMonthlyWidget(monthlySummaries: List<MonthlySummary>) {
    WidgetTitle("Monthly summaries")
    if (monthlySummaries.isEmpty()) {
        Text("No monthly data yet.")
        return
    }
    Column {
        monthlySummaries.forEach { monthly ->
            LabelValueRow(
                "${monthly.year}-${monthly.month.toString().padStart(2, '0')}",
                "Net: ${formatCents(monthly.summary.netCents)}",
            )
        }
    }
}

@Composable
fun TextAnnualWidget(annualSummaries: List<AnnualSummary>) {
    WidgetTitle("Annual summaries")
    if (annualSummaries.isEmpty()) {
        Text("No annual data yet.")
        return
    }
    Column {
        annualSummaries.forEach { annual ->
            LabelValueRow(annual.year.toString(), "Net: ${formatCents(annual.summary.netCents)}")
        }
    }
}

@Composable
private fun WidgetTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun LabelValueRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label)
        Text(text = value)
    }
}
