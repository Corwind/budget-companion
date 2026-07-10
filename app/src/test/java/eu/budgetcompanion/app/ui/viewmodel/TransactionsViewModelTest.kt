package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.model.TransferDetectionResult
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.usecase.CategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.DetectTransfersUseCase
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private fun tx(id: Long, accountId: Long, categoryId: Long? = null) = Transaction(
    id = id,
    accountId = accountId,
    date = LocalDate.of(2026, 1, 1),
    amountCents = -100,
    rawDescription = "desc$id",
    categoryId = categoryId,
    dedupKey = "key$id",
)

private class FakeTransactionRepository : TransactionRepository {
    var byAccount: Map<Long, List<Transaction>> = emptyMap()
    var allNonTransfer: List<Transaction> = emptyList()
    val updates = mutableListOf<Triple<Long, Long?, String?>>()
    val bulkCategorizeCalls = mutableListOf<Pair<List<Long>, Long?>>()
    val needsWantsTagCalls = mutableListOf<Pair<Long, NeedsWants?>>()

    override suspend fun insertAll(transactions: List<Transaction>): List<Long> = emptyList()
    override suspend fun getByAccount(accountId: Long): List<Transaction> = byAccount[accountId] ?: emptyList()
    override fun observeByAccount(accountId: Long): Flow<List<Transaction>> = flowOf(getByAccountBlocking(accountId))
    private fun getByAccountBlocking(accountId: Long) = byAccount[accountId] ?: emptyList()
    override suspend fun existingDedupKeys(accountId: Long): Set<String> = emptySet()
    override suspend fun getUncategorized(accountId: Long): List<Transaction> = emptyList()
    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) {
        updates.add(Triple(id, categoryId, normalizedMerchant))
    }
    override suspend fun getAllNonTransfer(): List<Transaction> = allNonTransfer
    override fun observeAllNonTransfer(): Flow<List<Transaction>> = flowOf(allNonTransfer)
    override suspend fun linkTransfer(idA: Long, idB: Long) {}
    override suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?) {
        bulkCategorizeCalls.add(ids to categoryId)
        val idSet = ids.toSet()
        allNonTransfer = allNonTransfer.map { if (it.id in idSet) it.copy(categoryId = categoryId) else it }
        byAccount = byAccount.mapValues { (_, txs) -> txs.map { if (it.id in idSet) it.copy(categoryId = categoryId) else it } }
    }
    override suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?) {
        needsWantsTagCalls.add(id to tag)
    }
    override suspend fun clearCategory(categoryId: Long) {}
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
    ) = TransactionsViewModel(transactionRepository, categoryRepository, categorize, detectTransfers, accountRepository)

    @Test
    fun `initial state is global scope with no transactions`() = runTest {
        val repository = FakeTransactionRepository()
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accountId).isNull()
        assertThat(viewModel.uiState.value.transactions).isEmpty()
    }

    @Test
    fun `global scope loads all non-transfer transactions with category names`() = runTest {
        val repository = FakeTransactionRepository().apply {
            allNonTransfer = listOf(tx(id = 1L, accountId = 1L, categoryId = 1L), tx(id = 2L, accountId = 2L))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        val names = viewModel.uiState.value.transactions.map { it.categoryName }
        assertThat(names).containsExactly("Groceries", "Uncategorized")
    }

    @Test
    fun `setAccount switches to per-account transactions`() = runTest {
        val repository = FakeTransactionRepository().apply {
            byAccount = mapOf(5L to listOf(tx(id = 3L, accountId = 5L, categoryId = 1L)))
        }
        val viewModel = buildViewModel(transactionRepository = repository)
        advanceUntilIdle()

        viewModel.setAccount(5L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accountId).isEqualTo(5L)
        assertThat(viewModel.uiState.value.transactions).hasSize(1)
        assertThat(viewModel.uiState.value.transactions[0].categoryName).isEqualTo("Groceries")
    }

    @Test
    fun `categorizeNow does nothing when no account selected`() = runTest {
        val categorize = FakeCategorizeTransactionsUseCase()
        val viewModel = buildViewModel(categorize = categorize)
        advanceUntilIdle()

        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).isEmpty()
    }

    @Test
    fun `categorizeNow calls use case for selected account and refreshes`() = runTest {
        val repository = FakeTransactionRepository()
        val categorize = FakeCategorizeTransactionsUseCase()
        val viewModel = buildViewModel(transactionRepository = repository, categorize = categorize)
        advanceUntilIdle()
        viewModel.setAccount(7L)
        advanceUntilIdle()

        repository.byAccount = mapOf(7L to listOf(tx(id = 9L, accountId = 7L, categoryId = 1L)))
        viewModel.categorizeNow()
        advanceUntilIdle()

        assertThat(categorize.calls).containsExactly(7L)
        assertThat(viewModel.uiState.value.transactions).hasSize(1)
    }

    @Test
    fun `uiState exposes accounts for name-based filtering`() = runTest {
        val account = Account(id = 5L, name = "Checking", type = AccountType.CHECKING)
        val repository = FakeTransactionRepository().apply {
            byAccount = mapOf(5L to listOf(tx(id = 1L, accountId = 5L, categoryId = 1L)))
        }
        val viewModel = buildViewModel(transactionRepository = repository, accountRepository = TxFakeAccountRepository(listOf(account)))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts).containsExactly(account)

        viewModel.setAccount(account.id)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accountId).isEqualTo(5L)
        assertThat(viewModel.uiState.value.transactions).hasSize(1)
    }

    @Test
    fun `detectTransfersNow calls use case and refreshes`() = runTest {
        val detectTransfers = FakeDetectTransfersUseCase()
        val viewModel = buildViewModel(detectTransfers = detectTransfers)
        advanceUntilIdle()

        viewModel.detectTransfersNow()
        advanceUntilIdle()

        assertThat(detectTransfers.calls).isEqualTo(1)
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
    fun `setAccount clears any in-progress selection`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()
        viewModel.enterSelectionMode(1L)

        viewModel.setAccount(9L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.selectionMode).isFalse()
        assertThat(viewModel.uiState.value.selectedIds).isEmpty()
    }

    @Test
    fun `uiState exposes categories for the bulk-categorize picker`() = runTest {
        val viewModel = buildViewModel()
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.categories).containsExactly(groceries)
    }
}
