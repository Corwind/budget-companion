package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.usecase.ImportRequest
import eu.budgetcompanion.app.domain.usecase.ImportResult
import eu.budgetcompanion.app.domain.usecase.ImportStatementUseCase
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

private class FakeBankProfileRepository(
    private val profiles: List<BankProfile> = emptyList(),
) : BankProfileRepository {
    override suspend fun upsert(profile: BankProfile): Long = 0L
    override suspend fun getById(id: Long): BankProfile? = profiles.firstOrNull { it.id == id }
    override suspend fun getAll(): List<BankProfile> = profiles
}

private class FakeImportStatementUseCase(
    private val result: ImportResult,
) : ImportStatementUseCase {
    var lastRequest: ImportRequest? = null

    override suspend fun import(request: ImportRequest): ImportResult {
        lastRequest = request
        return result
    }

    var lastCamtAccountId: Long? = null

    override suspend fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray): ImportResult {
        lastCamtAccountId = accountId
        return result
    }
}

class ImportViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial state loads available bank profiles`() = runTest {
        val repository = FakeBankProfileRepository(listOf(profile()))
        val viewModel = ImportViewModel(repository, FakeImportStatementUseCase(ImportResult.AlreadyImported))
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.bankProfiles).containsExactly(profile())
        assertThat(viewModel.uiState.value.lastOutcome).isNull()
    }

    @Test
    fun `import populates success outcome`() = runTest {
        val repository = FakeBankProfileRepository(listOf(profile()))
        val success = ImportResult.Success(batchId = 1L, importedCount = 3, duplicateCount = 1, parseErrors = emptyList())
        val importStatement = FakeImportStatementUseCase(success)
        val viewModel = ImportViewModel(repository, importStatement)
        advanceUntilIdle()

        viewModel.import(accountId = 42L, fileName = "file.csv", bytes = byteArrayOf(1, 2, 3), profileId = 1L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.lastOutcome).isEqualTo(ImportOutcome.Success(success))
        assertThat(importStatement.lastRequest?.accountId).isEqualTo(42L)
        assertThat(importStatement.lastRequest?.profile).isEqualTo(profile())
    }

    @Test
    fun `import populates already-imported outcome`() = runTest {
        val repository = FakeBankProfileRepository(listOf(profile()))
        val viewModel = ImportViewModel(repository, FakeImportStatementUseCase(ImportResult.AlreadyImported))
        advanceUntilIdle()

        viewModel.import(accountId = 1L, fileName = "file.csv", bytes = byteArrayOf(), profileId = 1L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.lastOutcome).isEqualTo(ImportOutcome.AlreadyImported)
    }

    @Test
    fun `import with unknown profile id yields error outcome`() = runTest {
        val repository = FakeBankProfileRepository(emptyList())
        val viewModel = ImportViewModel(repository, FakeImportStatementUseCase(ImportResult.AlreadyImported))
        advanceUntilIdle()

        viewModel.import(accountId = 1L, fileName = "file.csv", bytes = byteArrayOf(), profileId = 99L)
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.lastOutcome).isInstanceOf(ImportOutcome.Error::class.java)
    }
}
