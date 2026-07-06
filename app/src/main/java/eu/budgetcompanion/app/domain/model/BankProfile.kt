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
    val amountMode: AmountMode,
    val dateColumn: Int,
    val descriptionColumn: Int,
    val amountColumn: Int? = null,
    val debitColumn: Int? = null,
    val creditColumn: Int? = null,
)

enum class AmountMode {
    SINGLE_SIGNED,
    SEPARATE_DEBIT_CREDIT,
}
