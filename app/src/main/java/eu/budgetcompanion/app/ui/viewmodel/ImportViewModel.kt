package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.displayBankName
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
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

sealed interface ImportOutcome {
    data class Success(val result: ImportResult.Success) : ImportOutcome
    data object AlreadyImported : ImportOutcome
    data class Error(val message: String) : ImportOutcome
}

/**
 * What was auto-detected from a picked file, awaiting the user's confirm. [profile] is null for CAMT
 * or unrecognized files; [resolvedAccountId] is the auto-selected account (by number or the sole
 * account of the detected bank) or null when the user must choose.
 */
data class DetectedImport(
    val fileName: String,
    val bytes: ByteArray,
    val bankLabel: String,
    val isCamt: Boolean,
    val isRecognized: Boolean,
    val profile: BankProfile?,
    val candidateAccounts: List<Account>,
    val resolvedAccountId: Long?,
    val matchedByNumber: Boolean,
)

data class ImportUiState(
    val accounts: List<Account> = emptyList(),
    val bankProfiles: List<BankProfile> = emptyList(),
    val detected: DetectedImport? = null,
    val lastOutcome: ImportOutcome? = null,
    /** Current pipeline step while an import is running; null when idle. */
    val progress: ImportProgress? = null,
)

class ImportViewModel(
    private val accountRepository: AccountRepository,
    private val bankProfileRepository: BankProfileRepository,
    private val importStatement: ImportStatementUseCase,
    private val detector: StatementFormatDetector,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ImportUiState())
    val uiState: StateFlow<ImportUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(bankProfiles = bankProfileRepository.getAll())
        }
        viewModelScope.launch {
            accountRepository.observeAll().collect { accounts ->
                _uiState.value = _uiState.value.copy(accounts = accounts)
            }
        }
    }

    /** Step 1 (file-first): recognize the file and resolve a target account for the user to confirm. */
    fun analyze(fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            val accounts = accountRepository.getAll()
            val detected = when (val fmt = detector.detect(bytes)) {
                is StatementFormat.Csv -> {
                    // Match by display identity, not raw profile id: an account created against one
                    // of a bank's layout variants (e.g. Revolut's flat export) must still be
                    // recognized as a candidate when a file in another variant of the same bank
                    // (e.g. Revolut's consolidated export) is detected.
                    val profileById = _uiState.value.bankProfiles.associateBy { it.id }
                    val candidates = accounts.filter { acc ->
                        val accProfile = acc.bankProfileId?.let { profileById[it] }
                        accProfile != null && accProfile.displayBankName() == fmt.profile.displayBankName()
                    }
                    val byNumber = fmt.accountNumber?.let { n -> candidates.firstOrNull { it.accountNumber == n } }
                    val resolved = byNumber ?: candidates.singleOrNull()
                    DetectedImport(
                        fileName = fileName,
                        bytes = bytes,
                        bankLabel = fmt.profile.displayBankName(),
                        isCamt = false,
                        isRecognized = true,
                        profile = fmt.profile,
                        candidateAccounts = candidates.ifEmpty { accounts },
                        resolvedAccountId = resolved?.id,
                        matchedByNumber = byNumber != null,
                    )
                }

                StatementFormat.Camt053 -> DetectedImport(
                    fileName = fileName,
                    bytes = bytes,
                    bankLabel = "CAMT.053 (XML)",
                    isCamt = true,
                    isRecognized = true,
                    profile = null,
                    candidateAccounts = accounts,
                    resolvedAccountId = accounts.singleOrNull()?.id,
                    matchedByNumber = false,
                )

                StatementFormat.Unrecognized -> DetectedImport(
                    fileName = fileName,
                    bytes = bytes,
                    bankLabel = "Unrecognized",
                    isCamt = false,
                    isRecognized = false,
                    profile = null,
                    candidateAccounts = accounts,
                    resolvedAccountId = null,
                    matchedByNumber = false,
                )
            }
            _uiState.value = _uiState.value.copy(detected = detected, lastOutcome = null)
        }
    }

    /** Step 2: import the analyzed file into the confirmed [accountId]. */
    fun confirmImport(accountId: Long) {
        val d = _uiState.value.detected ?: return
        viewModelScope.launch {
            val outcome = when {
                d.isCamt -> collectImport(importStatement.importCamt053(accountId, d.fileName, d.bytes))
                d.profile != null -> collectImport(
                    importStatement.import(ImportRequest(accountId, d.fileName, d.bytes, d.profile)),
                )
                else -> ImportOutcome.Error("Unrecognized file — choose a bank manually")
            }
            _uiState.value = _uiState.value.copy(detected = null, lastOutcome = outcome, progress = null)
        }
    }

    fun clearDetection() {
        _uiState.value = _uiState.value.copy(detected = null)
    }

    /**
     * Creates an account from within the import form (e.g. when none exist yet or none match) and
     * invokes [onCreated] with its id once persisted, so the caller can auto-select it.
     */
    fun createAccountInline(
        name: String,
        type: AccountType,
        bankProfileId: Long?,
        accountNumber: String?,
        onCreated: (Long) -> Unit,
    ) {
        viewModelScope.launch {
            val id = accountRepository.upsert(
                Account(
                    name = name,
                    type = type,
                    bankProfileId = bankProfileId,
                    accountNumber = accountNumber?.takeIf { it.isNotBlank() },
                ),
            )
            onCreated(id)
        }
    }

    /** Manual fallback (unrecognized files): import with an explicitly chosen bank profile. */
    fun import(accountId: Long, fileName: String, bytes: ByteArray, profileId: Long) {
        viewModelScope.launch {
            val profile = bankProfileRepository.getById(profileId)
            val outcome = if (profile == null) {
                ImportOutcome.Error("Unknown bank profile: $profileId")
            } else {
                collectImport(importStatement.import(ImportRequest(accountId, fileName, bytes, profile)))
            }
            _uiState.value = _uiState.value.copy(detected = null, lastOutcome = outcome, progress = null)
        }
    }

    /**
     * Collects [progressFlow], updating [ImportUiState.progress] as each step arrives, and maps the
     * terminal [ImportProgress.Done] / [ImportProgress.Failed] value into an [ImportOutcome]. Any
     * exception surfacing from collection itself (rather than a [ImportProgress.Failed] emission) is
     * also reported as an error, so a crash mid-pipeline can never leave the caller hanging.
     */
    private suspend fun collectImport(progressFlow: Flow<ImportProgress>): ImportOutcome {
        var outcome: ImportOutcome = ImportOutcome.Error("Import did not complete")
        try {
            progressFlow.collect { step ->
                when (step) {
                    is ImportProgress.Done -> {
                        outcome = when (val result = step.result) {
                            is ImportResult.Success -> ImportOutcome.Success(result)
                            is ImportResult.AlreadyImported -> ImportOutcome.AlreadyImported
                        }
                    }
                    is ImportProgress.Failed -> outcome = ImportOutcome.Error(step.message)
                    else -> _uiState.value = _uiState.value.copy(progress = step)
                }
            }
        } catch (e: Exception) {
            outcome = ImportOutcome.Error(e.message ?: "Import failed")
        }
        return outcome
    }
}
