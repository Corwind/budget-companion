package eu.budgetcompanion.app.ui.viewmodel

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

private class FakeAccountRepository(
    initial: List<Account> = emptyList(),
) : AccountRepository {
    private val accounts = MutableStateFlow(initial)
    val upserted = mutableListOf<Account>()
    private var nextId = 1L

    override suspend fun upsert(account: Account): Long {
        if (account.id != 0L && accounts.value.any { it.id == account.id }) {
            upserted.add(account)
            accounts.value = accounts.value.map { if (it.id == account.id) account else it }
            return account.id
        }
        val id = nextId++
        val stored = account.copy(id = id)
        upserted.add(stored)
        accounts.value = accounts.value + stored
        return id
    }

    override suspend fun getById(id: Long): Account? = accounts.value.firstOrNull { it.id == id }

    override suspend fun getAll(): List<Account> = accounts.value

    override fun observeAll(): Flow<List<Account>> = accounts
}

private class FakeBankProfileRepository(private val profiles: List<BankProfile> = emptyList()) : BankProfileRepository {
    override suspend fun upsert(profile: BankProfile): Long = profile.id
    override suspend fun getById(id: Long): BankProfile? = profiles.firstOrNull { it.id == id }
    override suspend fun getAll(): List<BankProfile> = profiles
}

class AccountsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial state reflects observed accounts`() = runTest {
        val checking = Account(id = 1L, name = "Checking", type = AccountType.CHECKING)
        val repository = FakeAccountRepository(initial = listOf(checking))
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())

        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts).containsExactly(checking)
    }

    @Test
    fun `empty repository yields empty accounts list`() = runTest {
        val repository = FakeAccountRepository()
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())

        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts).isEmpty()
    }

    @Test
    fun `addAccount upserts and updates state`() = runTest {
        val repository = FakeAccountRepository()
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())
        advanceUntilIdle()

        viewModel.addAccount("Savings", AccountType.SAVINGS, bankProfileId = 7L, accountNumber = null)
        advanceUntilIdle()

        assertThat(repository.upserted).containsExactly(
            Account(id = 1L, name = "Savings", type = AccountType.SAVINGS, bankProfileId = 7L),
        )
        assertThat(viewModel.uiState.value.accounts).containsExactly(
            Account(id = 1L, name = "Savings", type = AccountType.SAVINGS, bankProfileId = 7L),
        )
    }

    @Test
    fun `editAccount updates name and number but preserves currency and bank`() = runTest {
        val original = Account(
            id = 1L,
            name = "Checking",
            type = AccountType.CHECKING,
            currency = "EUR",
            bankProfileId = 7L,
            accountNumber = "OLD-1",
        )
        val repository = FakeAccountRepository(initial = listOf(original))
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())
        advanceUntilIdle()

        viewModel.editAccount(id = 1L, name = "Main checking", type = AccountType.CHECKING, accountNumber = "NEW-9")
        advanceUntilIdle()

        val updated = viewModel.uiState.value.accounts.first { it.id == 1L }
        assertThat(updated.name).isEqualTo("Main checking")
        assertThat(updated.accountNumber).isEqualTo("NEW-9")
        assertThat(updated.type).isEqualTo(AccountType.CHECKING)
        assertThat(updated.currency).isEqualTo("EUR")
        assertThat(updated.bankProfileId).isEqualTo(7L)
    }

    @Test
    fun `editAccount changes the account type`() = runTest {
        val original = Account(id = 1L, name = "Checking", type = AccountType.CHECKING, bankProfileId = 7L)
        val repository = FakeAccountRepository(initial = listOf(original))
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())
        advanceUntilIdle()

        viewModel.editAccount(id = 1L, name = "Checking", type = AccountType.SAVINGS, accountNumber = null)
        advanceUntilIdle()

        val updated = viewModel.uiState.value.accounts.first { it.id == 1L }
        assertThat(updated.type).isEqualTo(AccountType.SAVINGS)
        assertThat(updated.bankProfileId).isEqualTo(7L)
    }

    @Test
    fun `editAccount with blank account number clears it`() = runTest {
        val original = Account(id = 1L, name = "Checking", type = AccountType.CHECKING, accountNumber = "OLD-1")
        val repository = FakeAccountRepository(initial = listOf(original))
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())
        advanceUntilIdle()

        viewModel.editAccount(id = 1L, name = "Checking", type = AccountType.CHECKING, accountNumber = " ")
        advanceUntilIdle()

        assertThat(viewModel.uiState.value.accounts.first { it.id == 1L }.accountNumber).isNull()
    }

    @Test
    fun `editAccount is a no-op for an unknown id`() = runTest {
        val repository = FakeAccountRepository()
        val viewModel = AccountsViewModel(repository, FakeBankProfileRepository())
        advanceUntilIdle()

        viewModel.editAccount(id = 42L, name = "Ghost", type = AccountType.CHECKING, accountNumber = null)
        advanceUntilIdle()

        assertThat(repository.upserted).isEmpty()
    }
}
