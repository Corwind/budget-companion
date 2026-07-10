package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.di.SharedFilterStore
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.filter.matchesAccount
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.usecase.CategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.DetectTransfersUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

private const val UNCATEGORIZED_LABEL = "Uncategorized"

data class TransactionWithCategory(
    val transaction: Transaction,
    val categoryName: String,
)

data class TransactionsUiState(
    val filter: SharedFilter = SharedFilter(),
    val accounts: List<Account> = emptyList(),
    val transactions: List<TransactionWithCategory> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
) {
    /** Non-null only when the filter narrows to exactly one account — required by [TransactionsViewModel.categorizeNow]. */
    val singleAccountId: Long? get() = filter.accountIds?.singleOrNull()
}

class TransactionsViewModel(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val categorizeTransactions: CategorizeTransactionsUseCase,
    private val detectTransfers: DetectTransfersUseCase,
    private val accountRepository: AccountRepository,
    private val sharedFilterStore: SharedFilterStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    private var lastFilter: SharedFilter? = null

    init {
        combine(
            sharedFilterStore.filter,
            transactionRepository.observeAllNonTransfer(),
            categoryRepository.observeAll(),
            accountRepository.observeAll(),
        ) { filter, transactions, categories, accounts ->
            val categoryNames = categories.associate { it.id to it.name }
            val scoped = transactions
                .filter { filter.matchesAccount(it.accountId) && filter.timeframe.contains(it.date) }
                .map { tx -> TransactionWithCategory(tx, tx.categoryId?.let { categoryNames[it] } ?: UNCATEGORIZED_LABEL) }
            TransactionsUiState(filter = filter, accounts = accounts, transactions = scoped, categories = categories)
        }.onEach { next ->
            // A changed filter invalidates any in-progress selection (its ids may no longer be in view);
            // tracked here (rather than via a second independent collector) to avoid two writers racing on _uiState.
            val filterChanged = lastFilter != null && lastFilter != next.filter
            lastFilter = next.filter
            _uiState.value = if (filterChanged) {
                next
            } else {
                next.copy(selectionMode = _uiState.value.selectionMode, selectedIds = _uiState.value.selectedIds)
            }
        }.launchIn(viewModelScope)
    }

    fun updateFilter(filter: SharedFilter) {
        sharedFilterStore.update(filter)
    }

    fun categorizeNow() {
        val accountId = _uiState.value.singleAccountId ?: return
        viewModelScope.launch {
            categorizeTransactions.categorizeUncategorized(accountId)
        }
    }

    fun detectTransfersNow() {
        viewModelScope.launch {
            detectTransfers.detectAndAutoLink()
        }
    }

    fun enterSelectionMode(transactionId: Long) {
        _uiState.value = _uiState.value.copy(selectionMode = true, selectedIds = setOf(transactionId))
    }

    fun toggleSelected(transactionId: Long) {
        val current = _uiState.value.selectedIds
        val updated = if (transactionId in current) current - transactionId else current + transactionId
        _uiState.value = _uiState.value.copy(selectedIds = updated, selectionMode = updated.isNotEmpty())
    }

    fun clearSelection() {
        _uiState.value = _uiState.value.copy(selectionMode = false, selectedIds = emptySet())
    }

    fun applyCategoryToSelected(categoryId: Long?) {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            transactionRepository.bulkSetCategory(ids, categoryId)
            clearSelection()
        }
    }

    fun applyNeedsWantsToSelected(tag: NeedsWants?) {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { transactionRepository.setNeedsWantsTag(it, tag) }
            clearSelection()
        }
    }
}
