package eu.budgetcompanion.app.domain.parser

import eu.budgetcompanion.app.domain.model.ParseResult

/**
 * Parses a CAMT.053 (ISO 20022 bank-to-customer statement) XML document into transactions. Unlike
 * CSV, the format is structured, so no per-bank column mapping ([eu.budgetcompanion.app.domain.model.BankProfile])
 * is needed. Implementations must not throw on malformed entries — those become [ParseResult.errors].
 */
fun interface Camt053Parser {
    fun parse(bytes: ByteArray): ParseResult
}
