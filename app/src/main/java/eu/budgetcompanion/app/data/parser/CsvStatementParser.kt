package eu.budgetcompanion.app.data.parser

import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.ParseError
import eu.budgetcompanion.app.domain.model.ParseResult
import eu.budgetcompanion.app.domain.model.ParsedTransaction
import eu.budgetcompanion.app.domain.parser.StatementParser
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * RFC4180-style CSV parser driven by a [BankProfile] column mapping.
 *
 * Malformed rows never throw: each failure is collected as a [ParseError] carrying the 1-based
 * line number of the offending record in the original file (a header, when present, is line 1).
 */
class CsvStatementParser : StatementParser {

    override fun parse(bytes: ByteArray, profile: BankProfile): ParseResult {
        val charset = Charset.forName(profile.charset)
        val text = stripBom(String(bytes, charset))

        val records = parseRecords(text, profile.delimiter)
            .filterNot { record -> record.fields.all { it.isBlank() } }

        val marker = profile.headerMarker
        val afterHeader = when {
            // Skip the preamble: drop everything up to and including the header row.
            marker != null -> {
                val headerIndex = records.indexOfFirst { it.raw.trimStart().startsWith(marker) }
                if (headerIndex >= 0) records.drop(headerIndex + 1) else records
            }
            profile.hasHeader && records.isNotEmpty() -> records.drop(1)
            else -> records
        }

        val terminator = profile.sectionTerminator
        val dataRows = if (terminator != null) {
            val terminatorIndex = afterHeader.indexOfFirst { it.raw.trimStart().startsWith(terminator) }
            if (terminatorIndex >= 0) afterHeader.take(terminatorIndex) else afterHeader
        } else {
            afterHeader
        }

        val transactions = mutableListOf<ParsedTransaction>()
        val errors = mutableListOf<ParseError>()

        for (record in dataRows) {
            try {
                transactions.add(toTransaction(record.fields, profile))
            } catch (e: Exception) {
                errors.add(ParseError(record.lineNumber, e.message ?: "parse error", record.raw))
            }
        }

        return ParseResult(transactions, errors)
    }

    private fun toTransaction(fields: List<String>, profile: BankProfile): ParsedTransaction {
        val dateText = column(fields, profile.dateColumn, "date")
        // Locale.ENGLISH: bank exports use English month names/abbreviations regardless of the
        // device's locale (e.g. Revolut's "Aug 22, 2023"), and numeric-only formats are unaffected.
        val date = LocalDate.from(DateTimeFormatter.ofPattern(profile.dateFormat, Locale.ENGLISH).parse(dateText))
        val description = column(fields, profile.descriptionColumn, "description")

        val amountCents = when (profile.amountMode) {
            AmountMode.SINGLE_SIGNED -> {
                val index = profile.amountColumn
                    ?: error("profile has SINGLE_SIGNED but no amountColumn")
                parseCents(column(fields, index, "amount"), profile)
            }

            AmountMode.SEPARATE_DEBIT_CREDIT -> {
                val debitIndex = profile.debitColumn
                    ?: error("profile has SEPARATE_DEBIT_CREDIT but no debitColumn")
                val creditIndex = profile.creditColumn
                    ?: error("profile has SEPARATE_DEBIT_CREDIT but no creditColumn")
                val debit = fields.getOrNull(debitIndex)?.trim().orEmpty()
                val credit = fields.getOrNull(creditIndex)?.trim().orEmpty()
                when {
                    debit.isBlank() && credit.isBlank() ->
                        error("both debit and credit are blank")

                    debit.isNotBlank() && credit.isNotBlank() ->
                        error("both debit and credit are present")

                    debit.isNotBlank() -> -abs(parseCents(debit, profile))
                    else -> abs(parseCents(credit, profile))
                }
            }
        }

        return ParsedTransaction(date, amountCents, description)
    }

    private fun column(fields: List<String>, index: Int, name: String): String {
        val value = fields.getOrNull(index)
            ?: error("missing $name column at index $index (row has ${fields.size} columns)")
        return value.trim()
    }

    private fun parseCents(raw: String, profile: BankProfile): Long {
        var normalized = raw
        if (profile.currencySymbol != null) {
            normalized = normalized.replace(profile.currencySymbol, "")
        }
        if (profile.groupingSeparator != null) {
            normalized = normalized.replace(profile.groupingSeparator.toString(), "")
        }
        normalized = normalized.replace(profile.decimalSeparator, '.')
        normalized = normalized.filterNot { it.isWhitespace() }
        if (normalized.isEmpty()) error("empty amount")
        return BigDecimal(normalized)
            .movePointRight(2)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    }

    private fun stripBom(text: String): String =
        if (text.startsWith('\uFEFF')) text.substring(1) else text

    private data class Record(val lineNumber: Int, val fields: List<String>, val raw: String)

    /**
     * Splits [text] into records honoring RFC4180 quoting: a double-quoted field may contain the
     * [delimiter] or embedded newlines, and a doubled quote ("") is a literal quote. Line numbers
     * are physical and 1-based; a record's number is the line on which it begins.
     */
    private fun parseRecords(text: String, delimiter: Char): List<Record> {
        val records = mutableListOf<Record>()
        val n = text.length
        var i = 0
        var line = 1

        while (i < n) {
            val startLine = line
            val rawStart = i
            var rawEnd = n
            val fields = mutableListOf<String>()
            val field = StringBuilder()
            var inQuotes = false
            var recordEnded = false

            while (i < n && !recordEnded) {
                val c = text[i]
                if (inQuotes) {
                    when {
                        c == '"' && i + 1 < n && text[i + 1] == '"' -> {
                            field.append('"')
                            i += 2
                        }

                        c == '"' -> {
                            inQuotes = false
                            i++
                        }

                        else -> {
                            if (c == '\n') line++
                            field.append(c)
                            i++
                        }
                    }
                } else {
                    when (c) {
                        '"' -> {
                            inQuotes = true
                            i++
                        }

                        delimiter -> {
                            fields.add(field.toString())
                            field.clear()
                            i++
                        }

                        '\r' -> {
                            rawEnd = i
                            i++
                            if (i < n && text[i] == '\n') i++
                            line++
                            recordEnded = true
                        }

                        '\n' -> {
                            rawEnd = i
                            i++
                            line++
                            recordEnded = true
                        }

                        else -> {
                            field.append(c)
                            i++
                        }
                    }
                }
            }

            fields.add(field.toString())
            records.add(Record(startLine, fields, text.substring(rawStart, rawEnd)))
        }

        return records
    }
}
