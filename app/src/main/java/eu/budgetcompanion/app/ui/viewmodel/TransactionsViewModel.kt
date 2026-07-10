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
import eu.budgetcompanion.app.domain.model.TransferCandidate
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.usecase.CategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.ConfirmTransferUseCase
import eu.budgetcompanion.app.domain.usecase.DetectTransfersUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

private const val UNCATEGORIZED_LABEL = "Uncategorized"
private const val UNCATEGORIZED_COLOR = "#9E9E9E"

data class TransactionWithCategory(
    val transaction: Transaction,
    val categoryName: String,
    val categoryColor: String,
)

data class TransactionsUiState(
    val filter: SharedFilter = SharedFilter(),
    val accounts: List<Account> = emptyList(),
    val transactions: List<TransactionWithCategory> = emptyList(),
    val categories: List<Category> = emptyList(),
    val selectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
    val ambiguousTransfers: List<TransferCandidate> = emptyList(),
) {
    /** The accounts [TransactionsViewModel.categorizeNow] would run against: the filter's accounts, or all known accounts when unfiltered. */
    val categorizableAccountIds: Set<Long> get() = filter.accountIds ?: accounts.map { it.id }.toSet()
}

class TransactionsViewModel(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val categorizeTransactions: CategorizeTransactionsUseCase,
    private val detectTransfers: DetectTransfersUseCase,
    private val accountRepository: AccountRepository,
    private val sharedFilterStore: SharedFilterStore,
    private val confirmTransfer: ConfirmTransferUseCase,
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
            val categoriesById = categories.associateBy { it.id }
            val scoped = transactions
                .filter { filter.matchesAccount(it.accountId) && filter.timeframe.contains(it.date) }
                .map { tx ->
                    val category = tx.categoryId?.let { categoriesById[it] }
                    TransactionWithCategory(
                        transaction = tx,
                        categoryName = category?.name ?: UNCATEGORIZED_LABEL,
                        categoryColor = category?.color ?: UNCATEGORIZED_COLOR,
                    )
                }
            TransactionsUiState(filter = filter, accounts = accounts, transactions = scoped, categories = categories)
        }.onEach { next ->
            // A changed filter invalidates any in-progress selection (its ids may no longer be in view);
            // tracked here (rather than via a second independent collector) to avoid two writers racing on _uiState.
            val filterChanged = lastFilter != null && lastFilter != next.filter
            lastFilter = next.filter
            _uiState.value = if (filterChanged) {
                next
            } else {
                next.copy(
                    selectionMode = _uiState.value.selectionMode,
                    selectedIds = _uiState.value.selectedIds,
                    ambiguousTransfers = _uiState.value.ambiguousTransfers,
                )
            }
        }.launchIn(viewModelScope)
    }

    fun updateFilter(filter: SharedFilter) {
        sharedFilterStore.update(filter)
    }

    fun categorizeNow() {
        val targetAccountIds = _uiState.value.categorizableAccountIds
        if (targetAccountIds.isEmpty()) return
        viewModelScope.launch {
            targetAccountIds.forEach { categorizeTransactions.categorizeUncategorized(it) }
        }
    }

    fun detectTransfersNow() {
        viewModelScope.launch {
            val result = detectTransfers.detectAndAutoLink()
            _uiState.value = _uiState.value.copy(ambiguousTransfers = result.ambiguous)
        }
    }

    fun confirmTransfer(candidate: TransferCandidate) {
        viewModelScope.launch {
            confirmTransfer.confirm(candidate.outgoing.id, candidate.incoming.id)
            _uiState.value = _uiState.value.copy(
                ambiguousTransfers = _uiState.value.ambiguousTransfers - candidate,
            )
        }
    }

    fun dismissAmbiguousTransfers() {
        _uiState.value = _uiState.value.copy(ambiguousTransfers = emptyList())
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

    fun applyCategoryToSelected(categoryId: Long?, includeSimilar: Boolean = false) {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val targetIds = if (includeSimilar) {
                (ids + transactionRepository.findSimilarTransactionIds(ids)).distinct()
            } else {
                ids
            }
            transactionRepository.bulkSetCategory(targetIds, categoryId)
            clearSelection()
        }
    }

    /** The name of the account on the other side of [transaction]'s transfer pair, or null if it isn't a resolvable transfer. */
    suspend fun resolveTransferAccountName(transaction: Transaction): String? {
        val pairId = transaction.transferPairId
        if (!transaction.isTransfer || pairId == null) return null
        val paired = transactionRepository.getById(pairId) ?: return null
        return accountRepository.getById(paired.accountId)?.name
    }

    fun applyNeedsWantsToSelected(tag: NeedsWants?) {
        val ids = _uiState.value.selectedIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { transactionRepository.setNeedsWantsTag(it, tag, manuallySet = true) }
            clearSelection()
        }
    }
}
