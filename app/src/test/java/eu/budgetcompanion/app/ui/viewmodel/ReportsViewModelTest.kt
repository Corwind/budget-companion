package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.di.SharedFilterStore
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.WidgetConfig
import eu.budgetcompanion.app.domain.model.WidgetType
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.WidgetConfigRepository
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

private class FakeWidgetConfigRepository(initial: List<WidgetConfig> = emptyList()) : WidgetConfigRepository {
    private val widgets = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1

    override suspend fun upsert(widget: WidgetConfig): Long {
        if (widget.id != 0L && widgets.value.any { it.id == widget.id }) {
            widgets.value = widgets.value.map { if (it.id == widget.id) widget else it }
            return widget.id
        }
        val id = nextId++
        widgets.value = widgets.value + widget.copy(id = id)
        return id
    }

    override fun observeAll(): Flow<List<WidgetConfig>> = widgets

    override suspend fun count(): Int = widgets.value.size

    override suspend fun delete(id: Long) {
        widgets.value = widgets.value.filterNot { it.id == id }
    }

    override suspend fun updatePosition(id: Long, position: Int) {
        widgets.value = widgets.value.map { if (it.id == id) it.copy(position = position) else it }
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
    fun `initial state streams from reporting for the default all-accounts all-time filter`() = runTest {
        val viewModel = ReportsViewModel(
            reporting(periodSummary = PeriodSummary(0, 0)),
            SharedFilterStore(),
            ReportsFakeAccountRepository(),
            FakeWidgetConfigRepository(),
        )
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
        val viewModel = ReportsViewModel(fakeReporting, SharedFilterStore(), ReportsFakeAccountRepository(), FakeWidgetConfigRepository())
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
        val viewModel = ReportsViewModel(fakeReporting, SharedFilterStore(), ReportsFakeAccountRepository(), FakeWidgetConfigRepository())
        advanceUntilIdle()

        fakeReporting.emitPeriodSummary(PeriodSummary(incomeCents = 50, spendingCents = 20))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.periodSummary).isEqualTo(PeriodSummary(50, 20))
    }

    @Test
    fun `uiState exposes accounts for the filter dialog`() = runTest {
        val account = Account(id = 5L, name = "Checking", type = AccountType.CHECKING)
        val viewModel = ReportsViewModel(
            reporting(), SharedFilterStore(), ReportsFakeAccountRepository(listOf(account)), FakeWidgetConfigRepository(),
        )
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts).containsExactly(account)
    }

    @Test
    fun `a filter set externally on the shared store is reflected without a direct VM call`() = runTest {
        val store = SharedFilterStore()
        val viewModel = ReportsViewModel(reporting(), store, ReportsFakeAccountRepository(), FakeWidgetConfigRepository())
        advanceUntilIdle()

        store.update(SharedFilter(accountIds = setOf(7L)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.filter.accountIds).containsExactly(7L)
    }

    @Test
    fun `default widgets are seeded exactly once when none exist yet`() = runTest {
        val widgetRepo = FakeWidgetConfigRepository()
        ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), widgetRepo)
        advanceUntilIdle()

        assertThat(widgetRepo.count()).isEqualTo(WidgetType.entries.size)
    }

    @Test
    fun `default widgets are not re-seeded on a fresh VM when some already exist`() = runTest {
        val widgetRepo = FakeWidgetConfigRepository(listOf(WidgetConfig(id = 1L, type = WidgetType.PIE_CATEGORY, position = 0)))
        ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), widgetRepo)
        advanceUntilIdle()

        assertThat(widgetRepo.count()).isEqualTo(1)
    }

    @Test
    fun `toggleEditMode flips edit mode`() = runTest {
        val viewModel = ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), FakeWidgetConfigRepository())
        advanceUntilIdle()

        viewModel.toggleEditMode()
        assertThat(viewModel.uiState.value.editMode).isTrue()

        viewModel.toggleEditMode()
        assertThat(viewModel.uiState.value.editMode).isFalse()
    }

    @Test
    fun `addWidget appends at the end with the next position`() = runTest {
        val widgetRepo = FakeWidgetConfigRepository(
            listOf(WidgetConfig(id = 1L, type = WidgetType.PIE_CATEGORY, position = 0)),
        )
        val viewModel = ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), widgetRepo)
        advanceUntilIdle()

        viewModel.addWidget(WidgetType.TEXT_ANNUAL)
        advanceUntilIdle()

        val widgets = viewModel.uiState.value.widgets.sortedBy { it.position }
        assertThat(widgets.map { it.type }).containsExactly(WidgetType.PIE_CATEGORY, WidgetType.TEXT_ANNUAL).inOrder()
        assertThat(widgets.last().position).isEqualTo(1)
    }

    @Test
    fun `removeWidget removes exactly that widget, leaving remaining positions with gaps intact`() = runTest {
        val widgetRepo = FakeWidgetConfigRepository(
            listOf(
                WidgetConfig(id = 1L, type = WidgetType.PIE_CATEGORY, position = 0),
                WidgetConfig(id = 2L, type = WidgetType.BAR_CATEGORY, position = 1),
            ),
        )
        val viewModel = ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), widgetRepo)
        advanceUntilIdle()

        viewModel.removeWidget(1L)
        advanceUntilIdle()

        val widgets = viewModel.uiState.value.widgets
        assertThat(widgets.map { it.id }).containsExactly(2L)
        assertThat(widgets.single().position).isEqualTo(1)
    }

    @Test
    fun `moveToPosition reorders widgets and persists compacted positions`() = runTest {
        val widgetRepo = FakeWidgetConfigRepository(
            listOf(
                WidgetConfig(id = 1L, type = WidgetType.PIE_CATEGORY, position = 0),
                WidgetConfig(id = 2L, type = WidgetType.BAR_CATEGORY, position = 1),
                WidgetConfig(id = 3L, type = WidgetType.TEXT_ANNUAL, position = 2),
            ),
        )
        val viewModel = ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), widgetRepo)
        advanceUntilIdle()

        viewModel.moveToPosition(id = 3L, targetIndex = 0)
        advanceUntilIdle()

        val widgets = viewModel.uiState.value.widgets.sortedBy { it.position }
        assertThat(widgets.map { it.id }).containsExactly(3L, 1L, 2L).inOrder()
    }

    @Test
    fun `moveToPosition is a no-op when the target index is the boundary already occupied`() = runTest {
        val widgetRepo = FakeWidgetConfigRepository(
            listOf(
                WidgetConfig(id = 1L, type = WidgetType.PIE_CATEGORY, position = 0),
                WidgetConfig(id = 2L, type = WidgetType.BAR_CATEGORY, position = 1),
            ),
        )
        val viewModel = ReportsViewModel(reporting(), SharedFilterStore(), ReportsFakeAccountRepository(), widgetRepo)
        advanceUntilIdle()

        viewModel.moveToPosition(id = 1L, targetIndex = 0)
        advanceUntilIdle()

        val widgets = viewModel.uiState.value.widgets.sortedBy { it.position }
        assertThat(widgets.map { it.id }).containsExactly(1L, 2L).inOrder()
    }
}
