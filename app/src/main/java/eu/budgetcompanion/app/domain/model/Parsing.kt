package eu.budgetcompanion.app.domain.model

import java.time.LocalDate

/** A transaction as read from a statement file, before dedup and persistence. */
data class ParsedTransaction(
    val date: LocalDate,
    val amountCents: Long,
    val rawDescription: String,
)

/** A row that could not be parsed. [lineNumber] is 1-based within the source file. */
data class ParseError(
    val lineNumber: Int,
    val message: String,
    val rawLine: String,
)

/** Outcome of parsing a statement file: the rows understood, plus any rows that failed. */
data class ParseResult(
    val transactions: List<ParsedTransaction>,
    val errors: List<ParseError> = emptyList(),
)
