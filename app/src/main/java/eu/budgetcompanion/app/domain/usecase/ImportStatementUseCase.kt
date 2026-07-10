package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.ParseError
import kotlinx.coroutines.flow.Flow

/** Inputs for importing one statement file into an account. */
data class ImportRequest(
    val accountId: Long,
    val fileName: String,
    val bytes: ByteArray,
    val profile: BankProfile,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImportRequest) return false
        return accountId == other.accountId &&
            fileName == other.fileName &&
            bytes.contentEquals(other.bytes) &&
            profile == other.profile
    }

    override fun hashCode(): Int {
        var result = accountId.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + profile.hashCode()
        return result
    }
}

sealed interface ImportResult {
    /**
     * @param importedCount transactions newly persisted
     * @param duplicateCount parsed rows skipped as already-present duplicates
     * @param parseErrors rows that could not be parsed
     */
    data class Success(
        val batchId: Long,
        val importedCount: Int,
        val duplicateCount: Int,
        val parseErrors: List<ParseError>,
    ) : ImportResult

    /** The exact file (by checksum) was already imported. */
    data object AlreadyImported : ImportResult
}

/**
 * A step in the import pipeline, emitted in order as [ImportStatementUseCase.import] /
 * [ImportStatementUseCase.importCamt053] progress, so the UI can show live status without blocking
 * on the whole pipeline. [Done] and [Failed] are terminal — exactly one of them is the last value
 * emitted by the flow.
 */
sealed interface ImportProgress {
    /** Checking whether this exact file (by checksum) was already imported. */
    data object CheckingDuplicate : ImportProgress

    /** Parsing the file into rows. */
    data object Parsing : ImportProgress

    /** Filtering out rows that are already present in the account. */
    data object Deduplicating : ImportProgress

    /** Persisting the import batch and the genuinely-new transactions. */
    data object Persisting : ImportProgress

    /** Running the rule engine / statistical classifier over newly-imported rows. */
    data object Categorizing : ImportProgress

    /** Re-scanning for transfer pairs across accounts. */
    data object DetectingTransfers : ImportProgress

    /** Terminal: the pipeline completed, successfully or as a no-op already-imported file. */
    data class Done(val result: ImportResult) : ImportProgress

    /** Terminal: the pipeline aborted with an error. */
    data class Failed(val message: String) : ImportProgress
}

/**
 * Orchestrates a statement import: checksum → whole-file dedup → parse → per-transaction
 * dedup → persist batch + new transactions → categorize → detect transfers. Each method returns a
 * [Flow] that emits an [ImportProgress] step as the pipeline advances, terminating in exactly one
 * [ImportProgress.Done] or [ImportProgress.Failed].
 */
interface ImportStatementUseCase {
    fun import(request: ImportRequest): Flow<ImportProgress>

    /**
     * Imports a CAMT.053 XML statement into [accountId]. Structured format, so no [BankProfile] is
     * needed; runs the same dedup → categorize → transfer-detection pipeline as CSV import.
     */
    fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray): Flow<ImportProgress>
}
