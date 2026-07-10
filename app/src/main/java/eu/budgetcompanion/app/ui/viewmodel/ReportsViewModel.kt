package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.di.SharedFilterStore
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.WidgetConfig
import eu.budgetcompanion.app.domain.model.WidgetType
import eu.budgetcompanion.app.domain.report.AnnualSummary
import eu.budgetcompanion.app.domain.report.CategorySpending
import eu.budgetcompanion.app.domain.report.MonthlySummary
import eu.budgetcompanion.app.domain.report.NeedsWantsBreakdown
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.WidgetConfigRepository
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
    val widgets: List<WidgetConfig> = emptyList(),
    val editMode: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(
    private val reporting: Reporting,
    private val sharedFilterStore: SharedFilterStore,
    private val accountRepository: AccountRepository,
    private val widgetConfigRepository: WidgetConfigRepository,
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
                    widgets = _uiState.value.widgets,
                    editMode = _uiState.value.editMode,
                )
            }
        }.onEach { _uiState.value = it }.launchIn(viewModelScope)

        viewModelScope.launch {
            accountRepository.observeAll().collect { accounts ->
                _uiState.value = _uiState.value.copy(accounts = accounts)
            }
        }

        viewModelScope.launch {
            if (widgetConfigRepository.count() == 0) {
                WidgetType.entries.forEachIndexed { index, type ->
                    widgetConfigRepository.upsert(WidgetConfig(type = type, position = index))
                }
            }
        }

        viewModelScope.launch {
            widgetConfigRepository.observeAll().collect { widgets ->
                _uiState.value = _uiState.value.copy(widgets = widgets)
            }
        }
    }

    fun updateFilter(filter: SharedFilter) {
        sharedFilterStore.update(filter)
    }

    fun toggleEditMode() {
        _uiState.value = _uiState.value.copy(editMode = !_uiState.value.editMode)
    }

    fun addWidget(type: WidgetType) {
        viewModelScope.launch {
            val nextPosition = (_uiState.value.widgets.maxOfOrNull { it.position } ?: -1) + 1
            widgetConfigRepository.upsert(WidgetConfig(type = type, position = nextPosition))
        }
    }

    fun removeWidget(id: Long) {
        viewModelScope.launch { widgetConfigRepository.delete(id) }
    }

    /** Moves the widget [id] to [targetIndex] among the currently sorted widgets, live during a drag. */
    fun moveToPosition(id: Long, targetIndex: Int) {
        val sorted = _uiState.value.widgets.sortedBy { it.position }.toMutableList()
        val fromIndex = sorted.indexOfFirst { it.id == id }
        if (fromIndex < 0) return
        val clampedTarget = targetIndex.coerceIn(0, sorted.size - 1)
        if (clampedTarget == fromIndex) return
        val item = sorted.removeAt(fromIndex)
        sorted.add(clampedTarget, item)

        viewModelScope.launch {
            sorted.forEachIndexed { index, widget ->
                if (widget.position != index) widgetConfigRepository.updatePosition(widget.id, index)
            }
        }
    }
}
