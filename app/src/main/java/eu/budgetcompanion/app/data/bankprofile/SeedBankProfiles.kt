package eu.budgetcompanion.app.data.bankprofile

import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile

/**
 * Starter [BankProfile]s for common French / EU banks, encoded from real user-provided CSV exports
 * (0-based column indices). Seeded into each profile's database on first run.
 */
object SeedBankProfiles {

    /**
     * Crédit Agricole — `;`-separated, ISO-8859-1. The export has a multi-line preamble before the
     * header `Date;Date valeur;Libellé;Débit euros;Crédit euros;`, so [BankProfile.headerMarker]
     * skips to it. Separate débit/crédit columns; the Libellé is a quoted, multi-line field.
     */
    private val creditAgricole = BankProfile(
        bankName = "Crédit Agricole",
        delimiter = ';',
        decimalSeparator = ',',
        groupingSeparator = ' ',
        dateFormat = "dd/MM/yyyy",
        charset = "ISO-8859-1",
        headerMarker = "Date;Date valeur;Libellé",
        amountMode = AmountMode.SEPARATE_DEBIT_CREDIT,
        dateColumn = 0,
        descriptionColumn = 2,
        debitColumn = 3,
        creditColumn = 4,
    )

    /**
     * BoursoBank — `;`-separated, UTF-8 (BOM). Header on line 0:
     * `dateOp;dateVal;label;suggestedLabel;category;categoryParent;amount;...`. Single signed amount
     * (quoted, comma decimals, space grouping, e.g. "-1 000,00").
     */
    private val boursoBank = BankProfile(
        bankName = "BoursoBank",
        delimiter = ';',
        decimalSeparator = ',',
        groupingSeparator = ' ',
        dateFormat = "yyyy-MM-dd",
        charset = "UTF-8",
        hasHeader = true,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 0,
        descriptionColumn = 2,
        amountColumn = 6,
    )

    /**
     * Revolut — `,`-separated, UTF-8. Header on line 0:
     * `Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance`.
     * Uses the Completed Date (a datetime) and the single signed Amount (dot decimals).
     */
    private val revolut = BankProfile(
        bankName = "Revolut",
        delimiter = ',',
        decimalSeparator = '.',
        groupingSeparator = null,
        dateFormat = "yyyy-MM-dd HH:mm:ss",
        charset = "UTF-8",
        hasHeader = true,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 3,
        descriptionColumn = 4,
        amountColumn = 5,
    )

    /**
     * Trade Republic — `,`-separated, UTF-8, all fields quoted. 23 columns; uses the clean `date`
     * column (col 1, yyyy-MM-dd), the signed `amount` (col 10, dot decimals) and `description`
     * (col 17).
     */
    private val tradeRepublic = BankProfile(
        bankName = "Trade Republic",
        delimiter = ',',
        decimalSeparator = '.',
        groupingSeparator = null,
        dateFormat = "yyyy-MM-dd",
        charset = "UTF-8",
        hasHeader = true,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 1,
        descriptionColumn = 17,
        amountColumn = 10,
    )

    /**
     * Revolut "consolidated statement" export — a multi-section report (account summaries, then a
     * per-account-type transaction table each) rather than a flat transaction CSV. The current
     * (checking) account's table starts after the header row
     * `Date,Description,Category,"Money in/out",Balance,"Tax withheld","Other taxes",Fees` and ends
     * at a `Total,...` row, before further tables for other account types (Flexible Cash Funds,
     * Investment Services) later in the same file — [BankProfile.headerMarker] skips to the start,
     * [BankProfile.sectionTerminator] stops before those unrelated tables. Amounts are quoted,
     * comma-grouped, and carry a "€" symbol (e.g. `"-€2,000.00"`); dates are English month
     * abbreviations (`Aug 22, 2023`).
     */
    private val revolutConsolidated = BankProfile(
        bankName = "Revolut Consolidated",
        delimiter = ',',
        decimalSeparator = '.',
        groupingSeparator = ',',
        dateFormat = "MMM d, yyyy",
        charset = "UTF-8",
        headerMarker = "Date,Description,Category,",
        sectionTerminator = "Total,",
        currencySymbol = "€",
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 0,
        descriptionColumn = 1,
        amountColumn = 3,
    )

    val profiles: List<BankProfile> = listOf(boursoBank, creditAgricole, revolut, revolutConsolidated, tradeRepublic)
}
