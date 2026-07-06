package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.CategoryType
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NecessaryBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private class FakeReporting(
    private val periodSummary: PeriodSummary,
    private val monthlySummaries: List<MonthlySummary>,
    private val annualSummaries: List<AnnualSummary>,
    private val categoryBreakdown: List<CategorySpending>,
    private val necessaryBreakdown: NecessaryBreakdown,
) : Reporting {
    val scopesSeen = mutableListOf<ReportScope>()

    override suspend fun periodSummary(scope: ReportScope): PeriodSummary {
        scopesSeen.add(scope)
        return periodSummary
    }

    override suspend fun monthlySummaries(scope: ReportScope): List<MonthlySummary> = monthlySummaries

    override suspend fun annualSummaries(scope: ReportScope): List<AnnualSummary> = annualSummaries

    override suspend fun categoryBreakdown(scope: ReportScope): List<CategorySpending> = categoryBreakdown

    override suspend fun necessaryBreakdown(scope: ReportScope): NecessaryBreakdown = necessaryBreakdown
}

class ReportsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial state has no data loaded`() = runTest {
        val viewModel = ReportsViewModel(
            FakeReporting(
                periodSummary = PeriodSummary(0, 0, 0),
                monthlySummaries = emptyList(),
                annualSummaries = emptyList(),
                categoryBreakdown = emptyList(),
                necessaryBreakdown = NecessaryBreakdown(0, 0),
            ),
        )
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.periodSummary).isNull()
        assertThat(viewModel.uiState.value.necessaryBreakdown).isNull()
    }

    @Test
    fun `load populates every field from reporting`() = runTest {
        val scope = ReportScope(accountId = 3L)
        val periodSummary = PeriodSummary(incomeCents = 1000, spendingCents = 400, savingsCents = 100)
        val monthly = listOf(MonthlySummary(2026, 1, periodSummary))
        val annual = listOf(AnnualSummary(2026, periodSummary))
        val categories = listOf(CategorySpending(1L, "Groceries", CategoryType.NECESSARY, 400))
        val necessary = NecessaryBreakdown(necessaryCents = 400, unnecessaryCents = 0)
        val reporting = FakeReporting(periodSummary, monthly, annual, categories, necessary)
        val viewModel = ReportsViewModel(reporting)
        advanceUntilIdle()

        viewModel.load(scope)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.scope).isEqualTo(scope)
        assertThat(state.periodSummary).isEqualTo(periodSummary)
        assertThat(state.monthlySummaries).isEqualTo(monthly)
        assertThat(state.annualSummaries).isEqualTo(annual)
        assertThat(state.categoryBreakdown).isEqualTo(categories)
        assertThat(state.necessaryBreakdown).isEqualTo(necessary)
        assertThat(reporting.scopesSeen).containsExactly(scope)
    }
}
