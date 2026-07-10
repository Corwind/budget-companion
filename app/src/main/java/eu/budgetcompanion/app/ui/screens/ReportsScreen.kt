package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.ui.chart.BarChart
import eu.budgetcompanion.app.ui.components.FilterButton
import eu.budgetcompanion.app.ui.format.formatCents
import eu.budgetcompanion.app.ui.viewmodel.ReportsViewModel

@Composable
fun ReportsScreen(viewModel: ReportsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(text = "Reports", style = MaterialTheme.typography.headlineSmall)
        }

        item {
            FilterButton(
                filter = state.filter,
                accounts = state.accounts,
                onApply = { viewModel.updateFilter(it) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            PeriodSummaryCard(state.periodSummary)
        }

        item {
            Text(text = "Category breakdown", style = MaterialTheme.typography.titleMedium)
        }

        if (state.categoryBreakdown.isEmpty()) {
            item { Text(text = "No categorized transactions yet.") }
        } else {
            item {
                BarChart(
                    values = state.categoryBreakdown.map { it.totalCents / 100f },
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                )
            }
            items(state.categoryBreakdown) { spending ->
                CategoryRow(spending)
            }
        }

        item {
            Text(text = "Needs vs. wants", style = MaterialTheme.typography.titleMedium)
        }

        item {
            NeedsWantsBreakdownRow(state.needsWantsBreakdown)
        }

        item {
            Text(text = "Monthly summaries", style = MaterialTheme.typography.titleMedium)
        }

        if (state.monthlySummaries.isEmpty()) {
            item { Text(text = "No monthly data yet.") }
        } else {
            items(state.monthlySummaries) { monthly ->
                MonthlySummaryRow(monthly)
            }
        }

        item {
            Text(text = "Annual summaries", style = MaterialTheme.typography.titleMedium)
        }

        if (state.annualSummaries.isEmpty()) {
            item { Text(text = "No annual data yet.") }
        } else {
            items(state.annualSummaries) { annual ->
                AnnualSummaryRow(annual)
            }
        }
    }
}

@Composable
private fun PeriodSummaryCard(summary: PeriodSummary?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (summary == null) {
                Text(text = "No data yet.")
            } else {
                Text(text = "Income: ${formatCents(summary.incomeCents)}")
                Text(text = "Spending: ${formatCents(summary.spendingCents)}")
                HorizontalDivider()
                Text(text = "Net: ${formatCents(summary.netCents)}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun CategoryRow(spending: CategorySpending) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = spending.categoryName)
        Text(text = formatCents(spending.totalCents))
    }
}

@Composable
private fun NeedsWantsBreakdownRow(breakdown: NeedsWantsBreakdown?) {
    if (breakdown == null) {
        Text(text = "No data yet.")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Needs")
            Text(text = formatCents(breakdown.needsCents))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Wants")
            Text(text = formatCents(breakdown.wantsCents))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = "Untagged")
            Text(text = formatCents(breakdown.untaggedCents))
        }
    }
}

@Composable
private fun MonthlySummaryRow(monthly: MonthlySummary) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = "${monthly.year}-${monthly.month.toString().padStart(2, '0')}")
        Text(text = "Net: ${formatCents(monthly.summary.netCents)}")
    }
}

@Composable
private fun AnnualSummaryRow(annual: AnnualSummary) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = annual.year.toString())
        Text(text = "Net: ${formatCents(annual.summary.netCents)}")
    }
}
