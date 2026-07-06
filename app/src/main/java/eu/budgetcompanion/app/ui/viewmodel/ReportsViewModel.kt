package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NecessaryBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.ReportScope
import eu.budgetcompanion.app.domain.report.Reporting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ReportsUiState(
    val scope: ReportScope = ReportScope(),
    val periodSummary: PeriodSummary? = null,
    val monthlySummaries: List<MonthlySummary> = emptyList(),
    val annualSummaries: List<AnnualSummary> = emptyList(),
    val categoryBreakdown: List<CategorySpending> = emptyList(),
    val necessaryBreakdown: NecessaryBreakdown? = null,
)

class ReportsViewModel(
    private val reporting: Reporting,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportsUiState())
    val uiState: StateFlow<ReportsUiState> = _uiState.asStateFlow()

    fun load(scope: ReportScope) {
        viewModelScope.launch {
            val periodSummary = reporting.periodSummary(scope)
            val monthlySummaries = reporting.monthlySummaries(scope)
            val annualSummaries = reporting.annualSummaries(scope)
            val categoryBreakdown = reporting.categoryBreakdown(scope)
            val necessaryBreakdown = reporting.necessaryBreakdown(scope)
            _uiState.value = ReportsUiState(
                scope = scope,
                periodSummary = periodSummary,
                monthlySummaries = monthlySummaries,
                annualSummaries = annualSummaries,
                categoryBreakdown = categoryBreakdown,
                necessaryBreakdown = necessaryBreakdown,
            )
        }
    }
}
