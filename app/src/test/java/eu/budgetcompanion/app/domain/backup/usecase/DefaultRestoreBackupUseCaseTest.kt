package eu.budgetcompanion.app.domain.backup.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.backup.BackupAccount
import eu.budgetcompanion.app.domain.backup.BackupBankProfile
import eu.budgetcompanion.app.domain.backup.BackupCategory
import eu.budgetcompanion.app.domain.backup.BackupCategoryRule
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.backup.BackupTransaction
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DefaultRestoreBackupUseCaseTest {

    private lateinit var recorder: CallRecorder
    private lateinit var accountRepository: FakeAccountRepository
    private lateinit var transactionRepository: FakeTransactionRepository
    private lateinit var categoryRepository: FakeCategoryRepository
    private lateinit var categoryRuleRepository: FakeCategoryRuleRepository
    private lateinit var bankProfileRepository: FakeBankProfileRepository
    private lateinit var useCase: DefaultRestoreBackupUseCase

    @Before
    fun setUp() {
        recorder = CallRecorder()
        accountRepository = FakeAccountRepository(recorder)
        transactionRepository = FakeTransactionRepository(recorder)
        categoryRepository = FakeCategoryRepository(recorder)
        categoryRuleRepository = FakeCategoryRuleRepository(recorder)
        bankProfileRepository = FakeBankProfileRepository(recorder)
        useCase = DefaultRestoreBackupUseCase(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            categoryRuleRepository = categoryRuleRepository,
            bankProfileRepository = bankProfileRepository,
        )
    }

    @Test
    fun `restore writes into fresh repos preserving ids in FK-safe order`() = runTest {
        val data = BackupData(
            exportedAtEpochMs = 1L,
            accounts = listOf(BackupAccount(id = 1, name = "Checking", type = "CHECKING", currency = "EUR")),
            categories = listOf(BackupCategory(id = 5, name = "Groceries", type = "NECESSARY", parentId = null)),
            categoryRules = listOf(
                BackupCategoryRule(id = 10, matcherType = "KEYWORD", pattern = "food", categoryId = 5, priority = 1, enabled = true),
                BackupCategoryRule(id = 11, matcherType = "MERCHANT", pattern = "old", categoryId = 5, priority = 0, enabled = false),
            ),
            bankProfiles = listOf(
                BackupBankProfile(
                    id = 20,
                    bankName = "Bank A",
                    delimiter = ";",
                    decimalSeparator = ",",
                    groupingSeparator = null,
                    dateFormat = "dd/MM/yyyy",
                    charset = "UTF-8",
                    hasHeader = true,
                    amountMode = "SINGLE_SIGNED",
                    dateColumn = 0,
                    descriptionColumn = 1,
                    amountColumn = 2,
                    debitColumn = null,
                    creditColumn = null,
                ),
            ),
            transactions = listOf(
                BackupTransaction(
                    id = 100,
                    accountId = 1,
                    dateEpochDay = 20000L,
                    amountCents = -500,
                    rawDescription = "Transfer out",
                    normalizedMerchant = null,
                    categoryId = null,
                    isTransfer = true,
                    transferPairId = 101,
                    sourceBatchId = null,
                    dedupKey = "d1",
                ),
                BackupTransaction(
                    id = 101,
                    accountId = 1,
                    dateEpochDay = 20000L,
                    amountCents = 500,
                    rawDescription = "Transfer in",
                    normalizedMerchant = null,
                    categoryId = null,
                    isTransfer = true,
                    transferPairId = 100,
                    sourceBatchId = null,
                    dedupKey = "d2",
                ),
            ),
        )

        useCase.restore(data)

        assertThat(accountRepository.store.keys).containsExactly(1L)
        assertThat(categoryRepository.store.keys).containsExactly(5L)
        assertThat(categoryRuleRepository.store.keys).containsExactly(10L, 11L)
        assertThat(categoryRuleRepository.store[11]!!.enabled).isFalse()
        assertThat(bankProfileRepository.store.keys).containsExactly(20L)
        assertThat(transactionRepository.store.keys).containsExactly(100L, 101L)
        assertThat(transactionRepository.store[100]!!.transferPairId).isEqualTo(101L)
        assertThat(transactionRepository.store[101]!!.transferPairId).isEqualTo(100L)

        val categoryIndex = recorder.log.indexOfFirst { it == "category:5" }
        val accountIndex = recorder.log.indexOfFirst { it == "account:1" }
        val profileIndex = recorder.log.indexOfFirst { it == "profile:20" }
        val ruleIndex = recorder.log.indexOfFirst { it == "rule:10" }
        val transactionsIndex = recorder.log.indexOfFirst { it.startsWith("transactions:") }

        assertThat(categoryIndex).isLessThan(ruleIndex)
        assertThat(accountIndex).isLessThan(transactionsIndex)
        assertThat(profileIndex).isLessThan(ruleIndex)
        assertThat(ruleIndex).isLessThan(transactionsIndex)
    }
}
