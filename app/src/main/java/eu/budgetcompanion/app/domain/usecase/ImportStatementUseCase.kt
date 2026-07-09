package eu.budgetcompanion.app.domain.usecase

import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.ParseError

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
 * Orchestrates a statement import: checksum → whole-file dedup → parse → per-transaction
 * dedup → persist batch + new transactions.
 */
interface ImportStatementUseCase {
    suspend fun import(request: ImportRequest): ImportResult

    /**
     * Imports a CAMT.053 XML statement into [accountId]. Structured format, so no [BankProfile] is
     * needed; runs the same dedup → categorize → transfer-detection pipeline as CSV import.
     */
    suspend fun importCamt053(accountId: Long, fileName: String, bytes: ByteArray): ImportResult
}
