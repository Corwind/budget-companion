package eu.budgetcompanion.app.domain.model

/**
 * Remembered per-bank CSV column mapping. Columns are referenced by 0-based index.
 *
 * [amountMode] selects how the signed amount is derived:
 * - [AmountMode.SINGLE_SIGNED]: one [amountColumn] holds a signed value.
 * - [AmountMode.SEPARATE_DEBIT_CREDIT]: [debitColumn] and [creditColumn] hold unsigned
 *   magnitudes; debit becomes negative, credit positive.
 */
data class BankProfile(
    val id: Long = 0,
    val bankName: String,
    val delimiter: Char,
    val decimalSeparator: Char,
    val groupingSeparator: Char? = null,
    val dateFormat: String,
    val charset: String = "UTF-8",
    val hasHeader: Boolean = true,
    /**
     * If set, the parser skips every row up to and including the first row whose raw text starts
     * with this marker (the header) — for banks whose exports have a multi-line preamble before the
     * header (e.g. Crédit Agricole). Takes precedence over [hasHeader]. Null = no preamble.
     */
    val headerMarker: String? = null,
    val amountMode: AmountMode,
    val dateColumn: Int,
    val descriptionColumn: Int,
    val amountColumn: Int? = null,
    val debitColumn: Int? = null,
    val creditColumn: Int? = null,
    /** Stripped from the amount column before numeric parsing — for exports that embed a currency symbol (e.g. "€1,041.10"). */
    val currencySymbol: String? = null,
    /**
     * If set, the parser stops taking data rows at (and excludes) the first row whose raw text
     * starts with this marker — for exports where the transaction table is followed by a summary
     * row and/or further, differently-shaped sections in the same file (e.g. a Revolut consolidated
     * statement's "Total" row, followed by other account types' tables). Null = read to EOF.
     */
    val sectionTerminator: String? = null,
)

enum class AmountMode {
    SINGLE_SIGNED,
    SEPARATE_DEBIT_CREDIT,
}
