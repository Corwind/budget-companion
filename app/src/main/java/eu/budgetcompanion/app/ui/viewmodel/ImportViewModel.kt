package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.usecase.ImportRequest
import eu.budgetcompanion.app.domain.usecase.ImportResult
import eu.budgetcompanion.app.domain.usecase.ImportStatementUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ImportOutcome {
    data class Success(val result: ImportResult.Success) : ImportOutcome
    data object AlreadyImported : ImportOutcome
    data class Error(val message: String) : ImportOutcome
}

data class ImportUiState(
    val bankProfiles: List<BankProfile> = emptyList(),
    val lastOutcome: ImportOutcome? = null,
)

class ImportViewModel(
    private val bankProfileRepository: BankProfileRepository,
    private val importStatement: ImportStatementUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val profiles = bankProfileRepository.getAll()
            _uiState.value = _uiState.value.copy(bankProfiles = profiles)
        }
    }

    fun import(accountId: Long, fileName: String, bytes: ByteArray, profileId: Long) {
        viewModelScope.launch {
            val outcome = try {
                val profile = bankProfileRepository.getById(profileId)
                if (profile == null) {
                    ImportOutcome.Error("Unknown bank profile: $profileId")
                } else {
                    when (
                        val result = importStatement.import(
                            ImportRequest(accountId = accountId, fileName = fileName, bytes = bytes, profile = profile),
                        )
                    ) {
                        is ImportResult.Success -> ImportOutcome.Success(result)
                        is ImportResult.AlreadyImported -> ImportOutcome.AlreadyImported
                    }
                }
            } catch (e: Exception) {
                ImportOutcome.Error(e.message ?: "Import failed")
            }
            _uiState.value = _uiState.value.copy(lastOutcome = outcome)
        }
    }

    /** Imports a CAMT.053 XML statement — no bank profile needed (the format is structured). */
    fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            val outcome = try {
                when (val result = importStatement.importCamt053(accountId, fileName, bytes)) {
                    is ImportResult.Success -> ImportOutcome.Success(result)
                    is ImportResult.AlreadyImported -> ImportOutcome.AlreadyImported
                }
            } catch (e: Exception) {
                ImportOutcome.Error(e.message ?: "Import failed")
            }
            _uiState.value = _uiState.value.copy(lastOutcome = outcome)
        }
    }
}
