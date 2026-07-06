package eu.budgetcompanion.app.domain.parser

import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.ParseResult

/**
 * Parses raw statement-file bytes into transactions using a [BankProfile] mapping.
 * Implementations decode bytes with the profile's charset and must not throw on malformed
 * rows — those are collected into [ParseResult.errors].
 */
interface StatementParser {
    fun parse(bytes: ByteArray, profile: BankProfile): ParseResult
}
