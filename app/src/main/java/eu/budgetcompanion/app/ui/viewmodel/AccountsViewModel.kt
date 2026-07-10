package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AccountsUiState(
    val accounts: List<Account> = emptyList(),
    /** Supported banks to choose from when creating an account. */
    val banks: List<BankProfile> = emptyList(),
)

class AccountsViewModel(
    private val accountRepository: AccountRepository,
    private val bankProfileRepository: BankProfileRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountsUiState())
    val uiState: StateFlow<AccountsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(banks = bankProfileRepository.getAll())
        }
        viewModelScope.launch {
            accountRepository.observeAll().collect { accounts ->
                _uiState.value = _uiState.value.copy(accounts = accounts)
            }
        }
    }

    /** Creates an account. [bankProfileId] is required (UI enforces selection); [accountNumber] optional. */
    fun addAccount(name: String, type: AccountType, bankProfileId: Long, accountNumber: String?) {
        viewModelScope.launch {
            accountRepository.upsert(
                Account(
                    name = name,
                    type = type,
                    bankProfileId = bankProfileId,
                    accountNumber = accountNumber?.takeIf { it.isNotBlank() },
                ),
            )
        }
    }

    /** Updates an existing account's name/type/number, preserving its currency/bankProfileId. No-op if [id] is unknown. */
    fun editAccount(id: Long, name: String, type: AccountType, accountNumber: String?) {
        val existing = _uiState.value.accounts.firstOrNull { it.id == id } ?: return
        viewModelScope.launch {
            accountRepository.upsert(
                existing.copy(name = name, type = type, accountNumber = accountNumber?.takeIf { it.isNotBlank() }),
            )
        }
    }
}
