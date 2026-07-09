package eu.budgetcompanion.app.data.parser

import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.parser.Camt053Parser

/**
 * STUB — replaced with the real DOM-based CAMT.053 parser in Phase 7. Returns an empty result so the
 * import pipeline + wiring compile and are exercised end-to-end before the parser lands.
 */
class DefaultCamt053Parser : Camt053Parser {
    override fun parse(bytes: ByteArray): ParseResult = ParseResult(emptyList())
}
