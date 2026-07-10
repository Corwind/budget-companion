package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.di.SharedFilterStore
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.AccountRepository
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

private class ReportsFakeAccountRepository(initial: List<Account> = emptyList()) : AccountRepository {
    private val accounts = MutableStateFlow(initial)
    override suspend fun upsert(account: Account): Long = account.id
    override suspend fun getById(id: Long): Account? = accounts.value.firstOrNull { it.id == id }
    override suspend fun getAll(): List<Account> = accounts.value
    override fun observeAll(): Flow<List<Account>> = accounts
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
    fun `initial state streams from reporting for the default all-accounts all-time filter`() = runTest {
        val viewModel = ReportsViewModel(reporting(periodSummary = PeriodSummary(0, 0)), SharedFilterStore(), ReportsFakeAccountRepository())
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.periodSummary).isEqualTo(PeriodSummary(0, 0))
        assertThat(viewModel.uiState.value.filter).isEqualTo(SharedFilter())
    }

    @Test
    fun `updateFilter switches scope and reflects reporting for it`() = runTest {
        val filter = SharedFilter(accountIds = setOf(3L))
        val periodSummary = PeriodSummary(incomeCents = 1000, spendingCents = 400)
        val monthly = listOf(MonthlySummary(2026, 1, periodSummary))
        val annual = listOf(AnnualSummary(2026, periodSummary))
        val categories = listOf(CategorySpending(1L, "Groceries", "#111111", 400))
        val needsWants = NeedsWantsBreakdown(needsCents = 400, wantsCents = 0, untaggedCents = 0)
        val fakeReporting = reporting(periodSummary, monthly, annual, categories, needsWants)
        val viewModel = ReportsViewModel(fakeReporting, SharedFilterStore(), ReportsFakeAccountRepository())
        advanceUntilIdle()

        viewModel.updateFilter(filter)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertThat(state.filter).isEqualTo(filter)
        assertThat(state.periodSummary).isEqualTo(periodSummary)
        assertThat(state.monthlySummaries).isEqualTo(monthly)
        assertThat(state.annualSummaries).isEqualTo(annual)
        assertThat(state.categoryBreakdown).isEqualTo(categories)
        assertThat(state.needsWantsBreakdown).isEqualTo(needsWants)
        assertThat(fakeReporting.scopesSeen).contains(filter)
    }

    @Test
    fun `uiState updates reactively when the underlying reporting flow re-emits`() = runTest {
        val fakeReporting = reporting(periodSummary = PeriodSummary(0, 0))
        val viewModel = ReportsViewModel(fakeReporting, SharedFilterStore(), ReportsFakeAccountRepository())
        advanceUntilIdle()

        fakeReporting.emitPeriodSummary(PeriodSummary(incomeCents = 50, spendingCents = 20))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.periodSummary).isEqualTo(PeriodSummary(50, 20))
    }

    @Test
    fun `uiState exposes accounts for the filter dialog`() = runTest {
        val account = Account(id = 5L, name = "Checking", type = AccountType.CHECKING)
        val viewModel = ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(listOf(account)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts).containsExactly(account)
    }

    @Test
    fun `a filter set externally on the shared store is reflected without a direct VM call`() = runTest {
        val store = SharedFilterStore()
        val viewModel = ReportsViewModel(reporting(), store, ReportsFakeAccountRepository())
        advanceUntilIdle()

        store.update(SharedFilter(accountIds = setOf(7L)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.filter.accountIds).containsExactly(7L)
    }
}
