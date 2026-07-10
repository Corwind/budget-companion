package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.launch

private const val UNCATEGORIZED_LABEL = "Uncategorized"

data class TransactionWithCategory(
    val transaction: Transaction,
    val categoryName: String,
)

data class TransactionsUiState(
    val accountId: Long? = null,
    val accounts: List<Account> = emptyList(),
    val transactions: List<TransactionWithCategory> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
)

class TransactionsViewModel(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val categorizeTransactions: CategorizeTransactionsUseCase,
    private val detectTransfers: DetectTransfersUseCase,
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionsUiState())
    val uiState: StateFlow<TransactionsUiState> = _uiState.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            accountRepository.observeAll().collect { accounts ->
                _uiState.value = _uiState.value.copy(accounts = accounts)
            }
        }
        viewModelScope.launch {
            categoryRepository.observeAll().collect { categories ->
                _uiState.value = _uiState.value.copy(categories = categories)
            }
        }
    }

    fun setAccount(accountId: Long?) {
        _uiState.value = _uiState.value.copy(accountId = accountId, selectionMode = false, selectedIds = emptySet())
        refresh()
    }

    fun categorizeNow() {
        val accountId = _uiState.value.accountId ?: return
        viewModelScope.launch {
            categorizeTransactions.categorizeUncategorized(accountId)
            refresh()
        }
    }

    fun detectTransfersNow() {
        viewModelScope.launch {
            detectTransfers.detectAndAutoLink()
            refresh()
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
            refresh()
        }
    }

    fun applyNeedsWantsToSelected(tag: NeedsWants?) {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { transactionRepository.setNeedsWantsTag(it, tag) }
            clearSelection()
            refresh()
        }
    }

    private fun refresh() {
        val accountId = _uiState.value.accountId
        viewModelScope.launch {
            val transactions = if (accountId != null) {
                transactionRepository.getByAccount(accountId)
            } else {
                transactionRepository.getAllNonTransfer()
            }
            val categoryNames = categoryRepository.getAll().associate { it.id to it.name }
            val withCategories = transactions.map { transaction ->
                TransactionWithCategory(
                    transaction = transaction,
                    categoryName = transaction.categoryId?.let { categoryNames[it] } ?: UNCATEGORIZED_LABEL,
                )
            }
            _uiState.value = _uiState.value.copy(transactions = withCategories)
        }
    }
}
