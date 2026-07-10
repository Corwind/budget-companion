package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.di.SharedFilterStore
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.AccountRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

data class ReportsUiState(
    val filter: SharedFilter = SharedFilter(),
    val accounts: List<Account> = emptyList(),
    val periodSummary: PeriodSummary? = null,
    val monthlySummaries: List<MonthlySummary> = emptyList(),
    val annualSummaries: List<AnnualSummary> = emptyList(),
    val categoryBreakdown: List<CategorySpending> = emptyList(),
    val needsWantsBreakdown: NeedsWantsBreakdown? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(
    private val reporting: Reporting,
    private val sharedFilterStore: SharedFilterStore,
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    init {
        sharedFilterStore.filter.flatMapLatest { filter ->
            combine(
                reporting.periodSummary(filter),
                reporting.monthlySummaries(filter),
                reporting.annualSummaries(filter),
                reporting.categoryBreakdown(filter),
                reporting.needsWantsBreakdown(filter),
            ) { periodSummary, monthlySummaries, annualSummaries, categoryBreakdown, needsWantsBreakdown ->
                ReportsUiState(
                    filter = filter,
                    accounts = _uiState.value.accounts,
                    periodSummary = periodSummary,
                    monthlySummaries = monthlySummaries,
                    annualSummaries = annualSummaries,
                    categoryBreakdown = categoryBreakdown,
                    needsWantsBreakdown = needsWantsBreakdown,
                )
            }
        }.onEach { _uiState.value = it }.launchIn(viewModelScope)

        viewModelScope.launch {
            accountRepository.observeAll().collect { accounts ->
                _uiState.value = _uiState.value.copy(accounts = accounts)
            }
        }
    }

    fun updateFilter(filter: SharedFilter) {
        sharedFilterStore.update(filter)
    }
}
