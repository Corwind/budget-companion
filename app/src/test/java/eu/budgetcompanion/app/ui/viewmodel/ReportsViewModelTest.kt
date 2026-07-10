package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private class FakeReporting(
    private val periodSummary: PeriodSummary,
    private val monthlySummaries: List<MonthlySummary>,
    private val annualSummaries: List<AnnualSummary>,
    private val categoryBreakdown: List<CategorySpending>,
    private val needsWantsBreakdown: NeedsWantsBreakdown,
) : Reporting {
    val scopesSeen = mutableListOf<ReportScope>()
    private val periodSummaryFlow = MutableStateFlow(periodSummary)

    override fun periodSummary(scope: ReportScope): Flow<PeriodSummary> {
        scopesSeen.add(scope)
        return periodSummaryFlow
    }

    override fun monthlySummaries(scope: ReportScope): Flow<List<MonthlySummary>> = MutableStateFlow(monthlySummaries)

    override fun annualSummaries(scope: ReportScope): Flow<List<AnnualSummary>> = MutableStateFlow(annualSummaries)

    override fun categoryBreakdown(scope: ReportScope): Flow<List<CategorySpending>> = MutableStateFlow(categoryBreakdown)

    override fun needsWantsBreakdown(scope: ReportScope): Flow<NeedsWantsBreakdown> = MutableStateFlow(needsWantsBreakdown)

    fun emitPeriodSummary(value: PeriodSummary) {
        periodSummaryFlow.value = value
    }
}

class ReportsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun reporting(
        periodSummary: PeriodSummary = PeriodSummary(0, 0),
        monthlySummaries: List<MonthlySummary> = emptyList(),
        annualSummaries: List<AnnualSummary> = emptyList(),
        categoryBreakdown: List<CategorySpending> = emptyList(),
        needsWantsBreakdown: NeedsWantsBreakdown = NeedsWantsBreakdown(0, 0, 0),
    ) = FakeReporting(periodSummary, monthlySummaries, annualSummaries, categoryBreakdown, needsWantsBreakdown)

    @Test
    fun `initial state streams from reporting for the default global scope`() = runTest {
        val viewModel = ReportsViewModel(reporting(periodSummary = PeriodSummary(0, 0)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.periodSummary).isEqualTo(PeriodSummary(0, 0))
        assertThat(viewModel.uiState.value.scope).isEqualTo(ReportScope())
    }

    @Test
    fun `setScope switches to the new scope and reflects reporting for it`() = runTest {
        val scope = ReportScope(accountId = 3L)
        val periodSummary = PeriodSummary(incomeCents = 1000, spendingCents = 400)
        val monthly = listOf(MonthlySummary(2026, 1, periodSummary))
        val annual = listOf(AnnualSummary(2026, periodSummary))
        val categories = listOf(CategorySpending(1L, "Groceries", "#111111", 400))
        val needsWants = NeedsWantsBreakdown(needsCents = 400, wantsCents = 0, untaggedCents = 0)
        val fakeReporting = reporting(periodSummary, monthly, annual, categories, needsWants)
        val viewModel = ReportsViewModel(fakeReporting)
        advanceUntilIdle()

        viewModel.setScope(scope)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.scope).isEqualTo(scope)
        assertThat(state.periodSummary).isEqualTo(periodSummary)
        assertThat(state.monthlySummaries).isEqualTo(monthly)
        assertThat(state.annualSummaries).isEqualTo(annual)
        assertThat(state.categoryBreakdown).isEqualTo(categories)
        assertThat(state.needsWantsBreakdown).isEqualTo(needsWants)
        assertThat(fakeReporting.scopesSeen).contains(scope)
    }

    @Test
    fun `uiState updates reactively when the underlying reporting flow re-emits`() = runTest {
        val fakeReporting = reporting(periodSummary = PeriodSummary(0, 0))
        val viewModel = ReportsViewModel(fakeReporting)
        advanceUntilIdle()

        fakeReporting.emitPeriodSummary(PeriodSummary(incomeCents = 50, spendingCents = 20))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.periodSummary).isEqualTo(PeriodSummary(50, 20))
    }
}
