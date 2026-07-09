package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.model.Account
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
    }

    fun setAccount(accountId: Long?) {
        _uiState.value = _uiState.value.copy(accountId = accountId)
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
