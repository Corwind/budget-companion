package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

data class ReportsUiState(
    val scope: ReportScope = ReportScope(),
    val periodSummary: PeriodSummary? = null,
    val monthlySummaries: List<MonthlySummary> = emptyList(),
    val annualSummaries: List<AnnualSummary> = emptyList(),
    val categoryBreakdown: List<CategorySpending> = emptyList(),
    val needsWantsBreakdown: NeedsWantsBreakdown? = null,
)

class ReportsViewModel(
    private val reporting: Reporting,
) : ViewModel() {

    private val _scope = MutableStateFlow(ReportScope())

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    init {
        _scope.flatMapLatest { scope ->
            combine(
                reporting.periodSummary(scope),
                reporting.monthlySummaries(scope),
                reporting.annualSummaries(scope),
                reporting.categoryBreakdown(scope),
                reporting.needsWantsBreakdown(scope),
            ) { periodSummary, monthlySummaries, annualSummaries, categoryBreakdown, needsWantsBreakdown ->
                ReportsUiState(
                    scope = scope,
                    periodSummary = periodSummary,
                    monthlySummaries = monthlySummaries,
                    annualSummaries = annualSummaries,
                    categoryBreakdown = categoryBreakdown,
                    needsWantsBreakdown = needsWantsBreakdown,
                )
            }
        }.onEach { _uiState.value = it }.launchIn(viewModelScope)
    }

    fun setScope(scope: ReportScope) {
        _scope.value = scope
    }
}
