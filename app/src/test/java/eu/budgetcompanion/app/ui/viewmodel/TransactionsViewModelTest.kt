package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.di.SharedFilterStore
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.TransferCandidate
import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.usecase.CategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.ConfirmTransferUseCase
import eu.budgetcompanion.app.domain.usecase.DetectTransfersUseCase
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private fun tx(
    id: Long,
    accountId: Long,
    categoryId: Long? = null,
    amountCents: Long = -100,
    normalizedMerchant: String? = null,
) = Transaction(
    id = id,
    accountId = accountId,
    date = LocalDate.of(2026, 1, 1),
    amountCents = amountCents,
    rawDescription = "desc$id",
    normalizedMerchant = normalizedMerchant,
    categoryId = categoryId,
    dedupKey = "key$id",
)

private class FakeTransactionRepository : TransactionRepository {
    private val allNonTransferFlow = MutableStateFlow<List<Transaction>>(emptyList())
    var allNonTransfer: List<Transaction>
        get() = allNonTransferFlow.value
        set(value) { allNonTransferFlow.value = value }
    val updates = mutableListOf<Triple<Long, Long?, String?>>()
    val bulkCategorizeCalls = mutableListOf<Pair<List<Long>, Long?>>()
    val needsWantsTagCalls = mutableListOf<Pair<Long, NeedsWants?>>()

    override suspend fun insertAll(transactions: List<Transaction>): List<Long> = emptyList()
    override suspend fun getByAccount(accountId: Long): List<Transaction> = allNonTransfer.filter { it.accountId == accountId }
    override suspend fun getById(id: Long): Transaction? = allNonTransfer.firstOrNull { it.id == id }
    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> =
        allNonTransferFlow.map { list -> list.filter { it.accountId == accountId } }
    override suspend fun existingDedupKeys(accountId: Long): Set<String> = emptySet()
    override suspend fun getUncategorized(accountId: Long): List<Transaction> = emptyList()
    override suspend fun getAutoCategorizable(accountId: Long): List<Transaction> = emptyList()
    override suspend fun getAllCategorized(): List<Transaction> = allNonTransfer.filter { it.categoryId != null }
    override suspend fun getAllNeedsWantsTagged(): List<Transaction> = allNonTransfer.filter { it.needsWantsTag != null }
    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) {
        updates.add(Triple(id, categoryId, normalizedMerchant))
    }
    override suspend fun getAllNonTransfer(): List<Transaction> = allNonTransfer
    override fun observeAllNonTransfer(): Flow<List<Transaction>> = allNonTransferFlow
    override suspend fun linkTransfer(idA: Long, idB: Long) {}
    override suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?) {
        bulkCategorizeCalls.add(ids to categoryId)
        val idSet = ids.toSet()
        allNonTransfer = allNonTransfer.map { if (it.id in idSet) it.copy(categoryId = categoryId, categoryManuallySet = true) else it }
    }
    override suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?, manuallySet: Boolean) {
        needsWantsTagCalls.add(id to tag)
        allNonTransfer = allNonTransfer.map { if (it.id == id) it.copy(needsWantsTag = tag, needsWantsManuallySet = manuallySet) else it }
    }
    override suspend fun clearCategory(categoryId: Long) {}
    override suspend fun findSimilarTransactionIds(referenceIds: List<Long>): List<Long> {
        val referenceIdSet = referenceIds.toSet()
        val refs = allNonTransfer.filter { it.id in referenceIdSet }
        return allNonTransfer
            .filter { tx ->
                tx.id !in referenceIdSet &&
                    refs.any { ref ->
                        tx.amountCents == ref.amountCents &&
                            (
                                (ref.normalizedMerchant != null && tx.normalizedMerchant == ref.normalizedMerchant) ||
                                    tx.accountId == ref.accountId
                                )
                    }
            }
            .map { it.id }
    }
}

private class FakeCategoryRepository(
    private val categories: List<Category> = emptyList(),
) : CategoryRepository {
    override suspend fun upsert(category: Category): Long = 0L
    override suspend fun getById(id: Long): Category? = categories.firstOrNull { it.id == id }
    override suspend fun getAll(): List<Category> = categories
    override fun observeAll(): Flow<List<Category>> = flowOf(categories)
    override suspend fun delete(id: Long) {}
    override suspend fun count(): Int = categories.size
}

private class FakeCategorizeTransactionsUseCase : CategorizeTransactionsUseCase {
    val calls = mutableListOf<Long>()
    var returnValue = 0

    override suspend fun categorizeUncategorized(accountId: Long): Int {
        calls.add(accountId)
        return returnValue
    }
}

private class FakeDetectTransfersUseCase : DetectTransfersUseCase {
    var calls = 0
    var result = TransferDetectionResult(emptyList(), emptyList())

    override suspend fun detectAndAutoLink(): TransferDetectionResult {
        calls++
        return result
    }
}

private class FakeConfirmTransferUseCase : ConfirmTransferUseCase {
    val calls = mutableListOf<Pair<Long, Long>>()

    override suspend fun confirm(outgoingId: Long, incomingId: Long) {
        calls.add(outgoingId to incomingId)
    }
}

private class TxFakeAccountRepository(initial: List<Account> = emptyList()) : AccountRepository {
    private val accounts = MutableStateFlow(initial)
    override suspend fun upsert(account: Account): Long {
        accounts.value = accounts.value.filterNot { it.id == account.id } + account
        return account.id
    }
    override suspend fun getById(id: Long): Account? = accounts.value.firstOrNull { it.id == id }
    override suspend fun getAll(): List<Account> = accounts.value
    override fun observeAll(): Flow<List<Account>> = accounts
}

class TransactionsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val groceries = Category(id = 1L, name = "Groceries", color = "#111111")

    private fun buildViewModel(
        transactionRepository: FakeTransactionRepository = FakeTransactionRepository(),
        categoryRepository: FakeCategoryRepository = FakeCategoryRepository(listOf(groceries)),
        categorize: FakeCategorizeTransactionsUseCase = FakeCategorizeTransactionsUseCase(),
        detectTransfers: FakeDetectTransfersUseCase = FakeDetectTransfersUseCase(),
        accountRepository: TxFakeAccountRepository = TxFakeAccountRepository(),
        sharedFilterStore: SharedFilterStore = SharedFilterStore(),
        confirmTransfer: FakeConfirmTransferUseCase = FakeConfirmTransferUseCase(),
    ) = TransactionsViewModel(
        transactionRepository,
        categoryRepository,
        categorize,
        detectTransfers,
        accountRepository,
        sharedFilterStore,
        confirmTransfer,
    )

    @Test
    fun `initial state is the default all-accounts all-time filter with no transactions`() = runTest {
        val repository = FakeTransactionRepository()
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.filter).isEqualTo(SharedFilter())
        assertThat(viewModel.uiState.value.transactions).isEmpty()
    }

    @Test
    fun `default filter loads all non-transfer transactions with category names`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L, categoryId = 1L), tx(id = 2L, accountId = 2L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        val names = viewModel.uiState.value.transactions.map { it.categoryName }
        assertThat(names).containsExactly("Groceries", "Uncategorized")
    }

    @Test
    fun `transactions carry the category color, defaulting to neutral gray when uncategorized`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L, categoryId = 1L), tx(id = 2L, accountId = 2L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        val colorsByCategory = viewModel.uiState.value.transactions.associate { it.categoryName to it.categoryColor }
        assertThat(colorsByCategory["Groceries"]).isEqualTo("#111111")
        assertThat(colorsByCategory["Uncategorized"]).isEqualTo("#9E9E9E")
    }

    @Test
    fun `updateFilter to a single account narrows the transaction list`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 3L, accountId = 5L, categoryId = 1L), tx(id = 4L, accountId = 6L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        viewModel.updateFilter(SharedFilter(accountIds = setOf(5L)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.filter.accountIds).containsExactly(5L)
        assertThat(viewModel.uiState.value.transactions).hasSize(1)
        assertThat(viewModel.uiState.value.transactions[0].categoryName).isEqualTo("Groceries")
    }

    @Test
    fun `categorizeNow does nothing when there are no accounts at all`() = runTest {
        val categorize = FakeCategorizeTransactionsUseCase()
        val viewModel = buildViewModel(categorize = categorize)
        advanceUntilIdle()

        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).isEmpty()
    }

    @Test
    fun `categorizeNow does nothing when the filter explicitly narrows to no accounts`() = runTest {
        val categorize = FakeCategorizeTransactionsUseCase()
        val account = Account(id = 1L, name = "Checking", type = AccountType.CHECKING)
        val viewModel = buildViewModel(categorize = categorize, accountRepository = TxFakeAccountRepository(listOf(account)))
        advanceUntilIdle()
        viewModel.updateFilter(SharedFilter(accountIds = emptySet()))
        advanceUntilIdle()

        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).isEmpty()
    }

    @Test
    fun `categorizeNow calls use case for the single filtered account`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 9L, accountId = 7L, categoryId = 1L))
        }
        val categorize = FakeCategorizeTransactionsUseCase()
        val viewModel = buildViewModel(transactionRepository = repository, categorize = categorize)
        advanceUntilIdle()
        viewModel.updateFilter(SharedFilter(accountIds = setOf(7L)))
        advanceUntilIdle()

        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).containsExactly(7L)
    }

    @Test
    fun `categorizeNow calls use case for every account when multiple accounts are selected`() = runTest {
        val categorize = FakeCategorizeTransactionsUseCase()
        val viewModel = buildViewModel(categorize = categorize)
        advanceUntilIdle()
        viewModel.updateFilter(SharedFilter(accountIds = setOf(1L, 2L)))
        advanceUntilIdle()

        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).containsExactly(1L, 2L)
    }

    @Test
    fun `categorizeNow calls use case for every known account when the filter is unscoped to all accounts`() = runTest {
        val categorize = FakeCategorizeTransactionsUseCase()
        val accounts = listOf(
            Account(id = 1L, name = "Checking", type = AccountType.CHECKING),
            Account(id = 2L, name = "Savings", type = AccountType.SAVINGS),
        )
        val viewModel = buildViewModel(categorize = categorize, accountRepository = TxFakeAccountRepository(accounts))
        advanceUntilIdle()

        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).containsExactly(1L, 2L)
    }

    @Test
    fun `uiState exposes accounts for the filter dialog`() = runTest {
        val account = Account(id = 5L, name = "Checking", type = AccountType.CHECKING)
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 5L, categoryId = 1L))
        }
        val viewModel = buildViewModel(transactionRepository = repository, accountRepository = TxFakeAccountRepository(listOf(account)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts).containsExactly(account)

        viewModel.updateFilter(SharedFilter(accountIds = setOf(account.id)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.filter.accountIds).containsExactly(5L)
        assertThat(viewModel.uiState.value.transactions).hasSize(1)
    }

    @Test
    fun `detectTransfersNow calls use case`() = runTest {
        val detectTransfers = FakeDetectTransfersUseCase()
        val viewModel = buildViewModel(detectTransfers = detectTransfers)
        advanceUntilIdle()

        viewModel.detectTransfersNow()
        advanceUntilIdle()

        assertThat(detectTransfers.calls).isEqualTo(1)
    }

    @Test
    fun `detectTransfersNow surfaces ambiguous candidates in ui state`() = runTest {
        val candidate = TransferCandidate(
            outgoing = tx(id = 1L, accountId = 1L, amountCents = -300_00),
            incoming = tx(id = 2L, accountId = 2L, amountCents = 300_00),
            dayGap = 0,
        )
        val detectTransfers = FakeDetectTransfersUseCase().apply {
            result = TransferDetectionResult(emptyList(), listOf(candidate))
        }
        val viewModel = buildViewModel(detectTransfers = detectTransfers)
        advanceUntilIdle()

        viewModel.detectTransfersNow()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.ambiguousTransfers).containsExactly(candidate)
    }

    @Test
    fun `confirmTransfer links the candidate and removes it from ambiguous transfers`() = runTest {
        val candidate = TransferCandidate(
            outgoing = tx(id = 1L, accountId = 1L, amountCents = -300_00),
            incoming = tx(id = 2L, accountId = 2L, amountCents = 300_00),
            dayGap = 0,
        )
        val otherCandidate = TransferCandidate(
            outgoing = tx(id = 3L, accountId = 1L, amountCents = -50_00),
            incoming = tx(id = 4L, accountId = 2L, amountCents = 50_00),
            dayGap = 1,
        )
        val detectTransfers = FakeDetectTransfersUseCase().apply {
            result = TransferDetectionResult(emptyList(), listOf(candidate, otherCandidate))
        }
        val confirmTransfer = FakeConfirmTransferUseCase()
        val viewModel = buildViewModel(detectTransfers = detectTransfers, confirmTransfer = confirmTransfer)
        advanceUntilIdle()
        viewModel.detectTransfersNow()
        advanceUntilIdle()

        viewModel.confirmTransfer(candidate)
        advanceUntilIdle()

        assertThat(confirmTransfer.calls).containsExactly(1L to 2L)
        assertThat(viewModel.uiState.value.ambiguousTransfers).containsExactly(otherCandidate)
    }

    @Test
    fun `dismissAmbiguousTransfers clears the list without confirming anything`() = runTest {
        val candidate = TransferCandidate(
            outgoing = tx(id = 1L, accountId = 1L, amountCents = -300_00),
            incoming = tx(id = 2L, accountId = 2L, amountCents = 300_00),
            dayGap = 0,
        )
        val detectTransfers = FakeDetectTransfersUseCase().apply {
            result = TransferDetectionResult(emptyList(), listOf(candidate))
        }
        val confirmTransfer = FakeConfirmTransferUseCase()
        val viewModel = buildViewModel(detectTransfers = detectTransfers, confirmTransfer = confirmTransfer)
        advanceUntilIdle()
        viewModel.detectTransfersNow()
        advanceUntilIdle()

        viewModel.dismissAmbiguousTransfers()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.ambiguousTransfers).isEmpty()
        assertThat(confirmTransfer.calls).isEmpty()
    }

    @Test
    fun `transaction list updates reactively after a bulk category change, with no manual refresh`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.transactions.single().categoryName).isEqualTo("Uncategorized")

        repository.bulkSetCategory(listOf(1L), 1L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.transactions.single().categoryName).isEqualTo("Groceries")
    }

    @Test
    fun `enterSelectionMode selects the initial transaction`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        viewModel.enterSelectionMode(42L)

        assertThat(viewModel.uiState.value.selectionMode).isTrue()
        assertThat(viewModel.uiState.value.selectedIds).containsExactly(42L)
    }

    @Test
    fun `toggleSelected adds and removes ids, exiting selection mode when empty`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)

        viewModel.toggleSelected(2L)
        assertThat(viewModel.uiState.value.selectedIds).containsExactly(1L, 2L)

        viewModel.toggleSelected(1L)
        viewModel.toggleSelected(2L)
        assertThat(viewModel.uiState.value.selectedIds).isEmpty()
        assertThat(viewModel.uiState.value.selectionMode).isFalse()
    }

    @Test
    fun `clearSelection exits selection mode and drops all selected ids`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)
        viewModel.toggleSelected(2L)

        viewModel.clearSelection()

        assertThat(viewModel.uiState.value.selectionMode).isFalse()
        assertThat(viewModel.uiState.value.selectedIds).isEmpty()
    }

    @Test
    fun `applyCategoryToSelected bulk-updates exactly the selected ids and exits selection mode`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L), tx(id = 2L, accountId = 1L), tx(id = 3L, accountId = 1L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)
        viewModel.toggleSelected(2L)

        viewModel.applyCategoryToSelected(1L)
        advanceUntilIdle()

        assertThat(repository.bulkCategorizeCalls).containsExactly(listOf(1L, 2L) to 1L)
        assertThat(viewModel.uiState.value.selectionMode).isFalse()
        assertThat(viewModel.uiState.value.selectedIds).isEmpty()
        val names = viewModel.uiState.value.transactions.associate { it.transaction.id to it.categoryName }
        assertThat(names[1L]).isEqualTo("Groceries")
        assertThat(names[2L]).isEqualTo("Groceries")
        assertThat(names[3L]).isEqualTo("Uncategorized")
    }

    @Test
    fun `applyCategoryToSelected with null clears category to Uncategorized`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L, categoryId = 1L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)

        viewModel.applyCategoryToSelected(null)
        advanceUntilIdle()

        assertThat(repository.bulkCategorizeCalls).containsExactly(listOf(1L) to null)
        assertThat(viewModel.uiState.value.transactions.single().categoryName).isEqualTo("Uncategorized")
    }

    @Test
    fun `applyCategoryToSelected does nothing when no transactions are selected`() = runTest {
        val repository = FakeTransactionRepository()
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        viewModel.applyCategoryToSelected(1L)
        advanceUntilIdle()

        assertThat(repository.bulkCategorizeCalls).isEmpty()
    }

    @Test
    fun `applyCategoryToSelected with includeSimilar also recategorizes matching same-amount same-merchant transactions`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(
                tx(id = 1L, accountId = 1L, amountCents = -500, normalizedMerchant = "NETFLIX"),
                tx(id = 2L, accountId = 2L, amountCents = -500, normalizedMerchant = "NETFLIX"),
                tx(id = 3L, accountId = 1L, amountCents = -500, normalizedMerchant = "SPOTIFY"),
                tx(id = 4L, accountId = 1L, amountCents = -999, normalizedMerchant = "NETFLIX"),
            )
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)

        viewModel.applyCategoryToSelected(1L, includeSimilar = true)
        advanceUntilIdle()

        // id 2: same amount + same merchant (different account) -> similar. id 3: same amount +
        // same account (different merchant) -> similar. id 4: same merchant but different amount -> not similar.
        val call = repository.bulkCategorizeCalls.single()
        assertThat(call.first.toSet()).containsExactly(1L, 2L, 3L)
        assertThat(call.second).isEqualTo(1L)
        assertThat(viewModel.uiState.value.selectionMode).isFalse()
    }

    @Test
    fun `applyCategoryToSelected without includeSimilar only updates the selected ids`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(
                tx(id = 1L, accountId = 1L, amountCents = -500, normalizedMerchant = "NETFLIX"),
                tx(id = 2L, accountId = 1L, amountCents = -500, normalizedMerchant = "NETFLIX"),
            )
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)

        viewModel.applyCategoryToSelected(1L)
        advanceUntilIdle()

        assertThat(repository.bulkCategorizeCalls).containsExactly(listOf(1L) to 1L)
    }

    @Test
    fun `applyNeedsWantsToSelected tags every selected transaction and clears selection`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L), tx(id = 2L, accountId = 1L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)
        viewModel.toggleSelected(2L)

        viewModel.applyNeedsWantsToSelected(NeedsWants.NEEDS)
        advanceUntilIdle()

        assertThat(repository.needsWantsTagCalls).containsExactly(1L to NeedsWants.NEEDS, 2L to NeedsWants.NEEDS)
        assertThat(viewModel.uiState.value.selectionMode).isFalse()
    }

    @Test
    fun `changing the shared filter clears any in-progress selection`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)

        viewModel.updateFilter(SharedFilter(accountIds = setOf(9L)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.selectionMode).isFalse()
        assertThat(viewModel.uiState.value.selectedIds).isEmpty()
    }

    @Test
    fun `resolveTransferAccountName returns null when the transaction is not a transfer`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val name = viewModel.resolveTransferAccountName(tx(id = 1L, accountId = 1L))

        assertThat(name).isNull()
    }

    @Test
    fun `resolveTransferAccountName resolves the paired transaction's account name`() = runTest {
        val savings = Account(id = 2L, name = "Savings", type = AccountType.SAVINGS)
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(
                tx(id = 1L, accountId = 1L).copy(isTransfer = true, transferPairId = 10L),
                tx(id = 10L, accountId = 2L).copy(isTransfer = true, transferPairId = 1L),
            )
        }
        val viewModel = buildViewModel(
            transactionRepository = repository,
            accountRepository = TxFakeAccountRepository(listOf(savings)),
        )
        advanceUntilIdle()

        val name = viewModel.resolveTransferAccountName(
            tx(id = 1L, accountId = 1L).copy(isTransfer = true, transferPairId = 10L),
        )

        assertThat(name).isEqualTo("Savings")
    }

    @Test
    fun `resolveTransferAccountName returns null when the paired transaction cannot be found`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        val name = viewModel.resolveTransferAccountName(
            tx(id = 1L, accountId = 1L).copy(isTransfer = true, transferPairId = 999L),
        )

        assertThat(name).isNull()
    }

    @Test
    fun `a filter set externally on the shared store is reflected without any direct VM call`() = runTest {
        val store = SharedFilterStore()
        val viewModel = buildViewModel(sharedFilterStore = store)
        advanceUntilIdle()

        store.update(SharedFilter(accountIds = setOf(3L)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.filter.accountIds).containsExactly(3L)
    }

    @Test
    fun `uiState exposes categories for the bulk-categorize picker`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.categories).containsExactly(groceries)
    }
}
