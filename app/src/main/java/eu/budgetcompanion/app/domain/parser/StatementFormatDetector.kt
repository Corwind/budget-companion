package eu.budgetcompanion.app.domain.parser

import eu.budgetcompanion.app.domain.model.BankProfile

/** What a picked statement file was recognized as. */
sealed interface StatementFormat {
    /** A CSV export matching a known [profile]; [accountNumber] is the bank account id if extractable. */
    data class Csv(val profile: BankProfile, val accountNumber: String?) : StatementFormat

    /** A CAMT.053 (ISO 20022) XML statement — no per-bank profile needed. */
    data object Camt053 : StatementFormat

    /** The file didn't match any known bank format. */
    data object Unrecognized : StatementFormat
}

/** Recognizes the bank/format of a statement file from its content, for import auto-detection. */
interface StatementFormatDetector {
    fun detect(bytes: ByteArray): StatementFormat
}
