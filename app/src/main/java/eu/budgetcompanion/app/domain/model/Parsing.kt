package eu.budgetcompanion.app.domain.model

import java.time.LocalDate
import java.time.LocalDateTime

/** A transaction as read from a statement file, before dedup and persistence. */
data class ParsedTransaction(
    val date: LocalDate,
    val amountCents: Long,
    val rawDescription: String,
    /** Precise booking date-time, when the source format carries one (e.g. CAMT.053 DtTm). Null for
     *  formats with day-only precision (essentially all CSV bank exports). */
    val bookedAt: LocalDateTime? = null,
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
