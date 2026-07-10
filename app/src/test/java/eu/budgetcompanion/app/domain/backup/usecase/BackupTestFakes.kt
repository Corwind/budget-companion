package eu.budgetcompanion.app.domain.backup.usecase

import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Records the order in which fakes are written to, so restore tests can assert FK-safe ordering. */
class CallRecorder {
    val log = mutableListOf<String>()
}

class FakeAccountRepository(private val recorder: CallRecorder? = null) : AccountRepository {
    val store = mutableMapOf<Long, Account>()
    private var nextId = 1L
    private val flow = MutableStateFlow<List<Account>>(emptyList())

    override suspend fun upsert(account: Account): Long {
        recorder?.log?.add("account:${account.id}")
        val id = if (account.id != 0L) account.id else nextId++
        store[id] = account.copy(id = id)
        flow.value = store.values.toList()
        return id
    }

    override suspend fun getById(id: Long): Account? = store[id]

    override suspend fun getAll(): List<Account> = store.values.toList()

    override fun observeAll() = flow.asStateFlow()
}

class FakeTransactionRepository(private val recorder: CallRecorder? = null) : TransactionRepository {
    val store = mutableMapOf<Long, Transaction>()
    private var nextId = 1L
    private val flow = MutableStateFlow<List<Transaction>>(emptyList())

    override suspend fun insertAll(transactions: List<Transaction>): List<Long> {
        recorder?.log?.add("transactions:${transactions.map { it.id }}")
        return transactions.map { txn ->
            val id = if (txn.id != 0L) txn.id else nextId++
            store[id] = txn.copy(id = id)
            id
        }.also { flow.value = store.values.toList() }
    }

    override suspend fun getByAccount(accountId: Long): List<Transaction> =
        store.values.filter { it.accountId == accountId }

    override suspend fun getById(id: Long): Transaction? = store[id]

    override fun observeByAccount(accountId: Long) = flow.asStateFlow()

    override suspend fun existingDedupKeys(accountId: Long): Set<String> =
        store.values.filter { it.accountId == accountId }.map { it.dedupKey }.toSet()

    override suspend fun getUncategorized(accountId: Long): List<Transaction> =
        store.values.filter { it.accountId == accountId && it.categoryId == null }

    override suspend fun getAutoCategorizable(accountId: Long): List<Transaction> =
        store.values.filter { it.accountId == accountId && !it.categoryManuallySet }

    override suspend fun getAllCategorized(): List<Transaction> = store.values.filter { it.categoryId != null }

    override suspend fun getAllNeedsWantsTagged(): List<Transaction> = store.values.filter { it.needsWantsTag != null }

    override suspend fun updateCategorization(id: Long, categoryId: Long?, normalizedMerchant: String?) {
        store[id]?.let { store[id] = it.copy(categoryId = categoryId, normalizedMerchant = normalizedMerchant) }
    }

    override suspend fun getAllNonTransfer(): List<Transaction> = store.values.filter { !it.isTransfer }

    override fun observeAllNonTransfer() = flow.asStateFlow()

    override suspend fun linkTransfer(idA: Long, idB: Long) {
        store[idA]?.let { store[idA] = it.copy(isTransfer = true, transferPairId = idB) }
        store[idB]?.let { store[idB] = it.copy(isTransfer = true, transferPairId = idA) }
    }

    override suspend fun bulkSetCategory(ids: List<Long>, categoryId: Long?) {
        ids.forEach { id -> store[id]?.let { store[id] = it.copy(categoryId = categoryId, categoryManuallySet = true) } }
    }

    override suspend fun setNeedsWantsTag(id: Long, tag: NeedsWants?, manuallySet: Boolean) {
        store[id]?.let { store[id] = it.copy(needsWantsTag = tag, needsWantsManuallySet = manuallySet) }
    }

    override suspend fun clearCategory(categoryId: Long) {
        store.values.filter { it.categoryId == categoryId }.forEach { store[it.id] = it.copy(categoryId = null) }
    }

    override suspend fun findSimilarTransactionIds(referenceIds: List<Long>): List<Long> = emptyList()
}

class FakeCategoryRepository(private val recorder: CallRecorder? = null) : CategoryRepository {
    val store = mutableMapOf<Long, Category>()
    private var nextId = 1L
    private val flow = MutableStateFlow<List<Category>>(emptyList())

    override suspend fun upsert(category: Category): Long {
        recorder?.log?.add("category:${category.id}")
        val id = if (category.id != 0L) category.id else nextId++
        store[id] = category.copy(id = id)
        flow.value = store.values.toList()
        return id
    }

    override suspend fun getById(id: Long): Category? = store[id]

    override suspend fun getAll(): List<Category> = store.values.toList()

    override fun observeAll() = flow.asStateFlow()

    override suspend fun delete(id: Long) {
        store.remove(id)
        flow.value = store.values.toList()
    }

    override suspend fun count(): Int = store.size
}

class FakeCategoryRuleRepository(private val recorder: CallRecorder? = null) : CategoryRuleRepository {
    val store = mutableMapOf<Long, CategoryRule>()
    private var nextId = 1L

    override suspend fun upsert(rule: CategoryRule): Long {
        recorder?.log?.add("rule:${rule.id}")
        val id = if (rule.id != 0L) rule.id else nextId++
        store[id] = rule.copy(id = id)
        return id
    }

    override suspend fun getById(id: Long): CategoryRule? = store[id]

    override suspend fun getAllOrderedByPriority(): List<CategoryRule> =
        store.values.filter { it.enabled }.sortedWith(compareByDescending<CategoryRule> { it.priority }.thenBy { it.id })

    override suspend fun getAll(): List<CategoryRule> = store.values.toList()

    override suspend fun findMerchantRule(pattern: String): CategoryRule? =
        store.values.firstOrNull { it.enabled && it.pattern.equals(pattern, ignoreCase = true) }

    override suspend fun delete(id: Long) {
        store.remove(id)
    }
}

class FakeBankProfileRepository(private val recorder: CallRecorder? = null) : BankProfileRepository {
    val store = mutableMapOf<Long, BankProfile>()
    private var nextId = 1L

    override suspend fun upsert(profile: BankProfile): Long {
        recorder?.log?.add("profile:${profile.id}")
        val id = if (profile.id != 0L) profile.id else nextId++
        store[id] = profile.copy(id = id)
        return id
    }

    override suspend fun getById(id: Long): BankProfile? = store[id]

    override suspend fun getAll(): List<BankProfile> = store.values.toList()
}
