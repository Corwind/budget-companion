package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.parser.StatementFormat
import eu.budgetcompanion.app.domain.parser.StatementFormatDetector
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.usecase.ImportProgress
import eu.budgetcompanion.app.domain.usecase.ImportRequest
import eu.budgetcompanion.app.domain.usecase.ImportResult
import eu.budgetcompanion.app.domain.usecase.ImportStatementUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private fun profile(id: Long = 1L, name: String = "Bank") = BankProfile(
    id = id,
    bankName = name,
    delimiter = ',',
    decimalSeparator = '.',
    dateFormat = "yyyy-MM-dd",
    amountMode = AmountMode.SINGLE_SIGNED,
    dateColumn = 0,
    descriptionColumn = 1,
    amountColumn = 2,
)

private class ImportFakeBankProfileRepository(private val profiles: List<BankProfile> = emptyList()) : BankProfileRepository {
    override suspend fun upsert(profile: BankProfile): Long = 0L
    override suspend fun getById(id: Long): BankProfile? = profiles.firstOrNull { it.id == id }
    override suspend fun getAll(): List<BankProfile> = profiles
}

private class ImportFakeAccountRepository(initial: List<Account> = emptyList()) : AccountRepository {
    private val accounts = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1

    override suspend fun upsert(account: Account): Long {
        if (account.id != 0L && accounts.value.any { it.id == account.id }) {
            accounts.value = accounts.value.map { if (it.id == account.id) account else it }
            return account.id
        }
        val id = nextId++
        accounts.value = accounts.value + account.copy(id = id)
        return id
    }

    override suspend fun getById(id: Long): Account? = accounts.value.firstOrNull { it.id == id }
    override suspend fun getAll(): List<Account> = accounts.value
    override fun observeAll(): Flow<List<Account>> = accounts
}

private class FakeDetector(var result: StatementFormat) : StatementFormatDetector {
    override fun detect(bytes: ByteArray): StatementFormat = result
}

private class FakeImportStatementUseCase(private val result: ImportResult) : ImportStatementUseCase {
    var lastRequest: ImportRequest? = null
    var lastCamtAccountId: Long? = null

    override fun import(request: ImportRequest): Flow<ImportProgress> {
        lastRequest = request
        return flowOf(ImportProgress.Persisting, ImportProgress.Done(result))
    }

    override fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray): Flow<ImportProgress> {
        lastCamtAccountId = accountId
        return flowOf(ImportProgress.Persisting, ImportProgress.Done(result))
    }
}

class ImportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val success = ImportResult.Success(batchId = 1L, importedCount = 3, duplicateCount = 1, parseErrors = emptyList())

    private fun vm(
        accounts: List<Account> = emptyList(),
        profiles: List<BankProfile> = listOf(profile()),
        detector: StatementFormatDetector = FakeDetector(StatementFormat.Unrecognized),
        result: ImportResult = success,
        useCase: FakeImportStatementUseCase = FakeImportStatementUseCase(result),
    ) = ImportViewModel(ImportFakeAccountRepository(accounts), ImportFakeBankProfileRepository(profiles), useCase, detector) to useCase

    @Test
    fun `initial state loads accounts and profiles`() = runTest {
        val (viewModel, _) = vm(accounts = listOf(Account(id = 5, name = "Checking", type = AccountType.CHECKING, bankProfileId = 1L)))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.accounts.map { it.id }).containsExactly(5L)
        assertThat(viewModel.uiState.value.bankProfiles).containsExactly(profile())
    }

    @Test
    fun `analyze resolves the account by number and confirmImport imports it`() = runTest {
        val account = Account(id = 5, name = "Checking", type = AccountType.CHECKING, bankProfileId = 1L, accountNumber = "ACC-9")
        val other = Account(id = 6, name = "Second", type = AccountType.CHECKING, bankProfileId = 1L, accountNumber = "ACC-0")
        val (viewModel, useCase) = vm(
            accounts = listOf(account, other),
            detector = FakeDetector(StatementFormat.Csv(profile(), accountNumber = "ACC-9")),
        )
        advanceUntilIdle()

        viewModel.analyze("file.csv", byteArrayOf(1))
        advanceUntilIdle()
        val detected = viewModel.uiState.value.detected!!
        assertThat(detected.isRecognized).isTrue()
        assertThat(detected.resolvedAccountId).isEqualTo(5L)
        assertThat(detected.matchedByNumber).isTrue()

        viewModel.confirmImport(5L)
        advanceUntilIdle()
        assertThat(useCase.lastRequest?.accountId).isEqualTo(5L)
        assertThat(useCase.lastRequest?.profile).isEqualTo(profile())
        assertThat(viewModel.uiState.value.lastOutcome).isEqualTo(ImportOutcome.Success(success))
        assertThat(viewModel.uiState.value.detected).isNull()
    }

    @Test
    fun `analyze resolves the sole account of the detected bank`() = runTest {
        val account = Account(id = 5, name = "Checking", type = AccountType.CHECKING, bankProfileId = 1L)
        val (viewModel, _) = vm(accounts = listOf(account), detector = FakeDetector(StatementFormat.Csv(profile(), accountNumber = null)))
        advanceUntilIdle()

        viewModel.analyze("file.csv", byteArrayOf(1))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.detected?.resolvedAccountId).isEqualTo(5L)
        assertThat(viewModel.uiState.value.detected?.matchedByNumber).isFalse()
    }

    @Test
    fun `analyze matches an account created under one Revolut layout to a file detected as the other`() = runTest {
        val flatRevolut = profile(id = 10L, name = "Revolut")
        val consolidatedRevolut = profile(id = 11L, name = "Revolut Consolidated")
        val account = Account(id = 5, name = "Revolut EUR", type = AccountType.CHECKING, bankProfileId = 10L)
        val (viewModel, _) = vm(
            accounts = listOf(account),
            profiles = listOf(flatRevolut, consolidatedRevolut),
            detector = FakeDetector(StatementFormat.Csv(consolidatedRevolut, accountNumber = null)),
        )
        advanceUntilIdle()

        viewModel.analyze("consolidated.csv", byteArrayOf(1))
        advanceUntilIdle()

        val detected = viewModel.uiState.value.detected!!
        assertThat(detected.candidateAccounts.map { it.id }).containsExactly(5L)
        assertThat(detected.resolvedAccountId).isEqualTo(5L)
        assertThat(detected.bankLabel).isEqualTo("Revolut")
    }

    @Test
    fun `analyze CAMT confirmImport routes to camt import`() = runTest {
        val account = Account(id = 8, name = "Main", type = AccountType.CHECKING, bankProfileId = 1L)
        val (viewModel, useCase) = vm(accounts = listOf(account), detector = FakeDetector(StatementFormat.Camt053))
        advanceUntilIdle()

        viewModel.analyze("stmt.xml", byteArrayOf(1))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.detected?.isCamt).isTrue()

        viewModel.confirmImport(8L)
        advanceUntilIdle()
        assertThat(useCase.lastCamtAccountId).isEqualTo(8L)
        assertThat(viewModel.uiState.value.lastOutcome).isEqualTo(ImportOutcome.Success(success))
    }

    @Test
    fun `analyze unrecognized leaves the file for manual selection`() = runTest {
        val account = Account(id = 8, name = "Main", type = AccountType.CHECKING, bankProfileId = 1L)
        val (viewModel, _) = vm(accounts = listOf(account), detector = FakeDetector(StatementFormat.Unrecognized))
        advanceUntilIdle()

        viewModel.analyze("mystery.csv", byteArrayOf(1))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.detected?.isRecognized).isFalse()
    }

    @Test
    fun `analyze with zero accounts does not block and yields no candidates`() = runTest {
        val (viewModel, _) = vm(
            accounts = emptyList(),
            detector = FakeDetector(StatementFormat.Csv(profile(), accountNumber = "ACC-9")),
        )
        advanceUntilIdle()

        viewModel.analyze("file.csv", byteArrayOf(1))
        advanceUntilIdle()

        val detected = viewModel.uiState.value.detected!!
        assertThat(detected.candidateAccounts).isEmpty()
        assertThat(detected.resolvedAccountId).isNull()
    }

    @Test
    fun `createAccountInline creates the account and reports its id`() = runTest {
        val (viewModel, _) = vm(accounts = emptyList())
        advanceUntilIdle()

        var createdId: Long? = null
        viewModel.createAccountInline(
            name = "New checking",
            type = AccountType.CHECKING,
            bankProfileId = 1L,
            accountNumber = null,
        ) { id -> createdId = id }
        advanceUntilIdle()

        assertThat(createdId).isNotNull()
        assertThat(viewModel.uiState.value.accounts.map { it.name }).containsExactly("New checking")
    }

    @Test
    fun `createAccountInline then confirmImport succeeds with the new account`() = runTest {
        val (viewModel, useCase) = vm(
            accounts = emptyList(),
            detector = FakeDetector(StatementFormat.Csv(profile(), accountNumber = null)),
        )
        advanceUntilIdle()
        viewModel.analyze("file.csv", byteArrayOf(1))
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.detected?.resolvedAccountId).isNull()

        var createdId: Long? = null
        viewModel.createAccountInline("New checking", AccountType.CHECKING, 1L, null) { id -> createdId = id }
        advanceUntilIdle()
        val newId = createdId!!

        viewModel.confirmImport(newId)
        advanceUntilIdle()

        assertThat(useCase.lastRequest?.accountId).isEqualTo(newId)
        assertThat(viewModel.uiState.value.lastOutcome).isEqualTo(ImportOutcome.Success(success))
    }

    @Test
    fun `confirmImport clears progress once the flow reaches its terminal state`() = runTest {
        val account = Account(id = 5, name = "Checking", type = AccountType.CHECKING, bankProfileId = 1L)
        val (viewModel, _) = vm(accounts = listOf(account), detector = FakeDetector(StatementFormat.Csv(profile(), accountNumber = null)))
        advanceUntilIdle()

        viewModel.analyze("file.csv", byteArrayOf(1))
        advanceUntilIdle()

        viewModel.confirmImport(5L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.progress).isNull()
        assertThat(viewModel.uiState.value.lastOutcome).isEqualTo(ImportOutcome.Success(success))
    }

    @Test
    fun `manual import with unknown profile yields error`() = runTest {
        val (viewModel, _) = vm(profiles = emptyList())
        advanceUntilIdle()

        viewModel.import(accountId = 1L, fileName = "f.csv", bytes = byteArrayOf(), profileId = 99L)
        advanceUntilIdle()
        assertThat(viewModel.uiState.value.lastOutcome).isInstanceOf(ImportOutcome.Error::class.java)
    }
}
