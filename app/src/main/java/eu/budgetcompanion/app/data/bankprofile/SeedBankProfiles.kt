package eu.budgetcompanion.app.data.bankprofile

import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile

/**
 * Best-effort starting [BankProfile]s for common French / EU banks.
 *
 * WE HAVE NO REAL SAMPLE EXPORTS. Each column mapping below encodes the best-known PUBLIC layout
 * and MUST be verified against a real CSV export before being trusted in production. Column indices
 * are 0-based.
 */
object SeedBankProfiles {

    /**
     * BoursoBank — CSV export.
     *
     * Assumed layout (';'-separated, header present):
     * `dateOp;dateVal;label;category;categoryParent;supplierFound;amount;...`
     * Assumed indices: date = 0 (dateOp), description = 2 (label), amount = 6.
     * Amount is a single signed value with ',' decimals and no grouping separator.
     * NEEDS VERIFICATION against a real BoursoBank export.
     */
    private val boursoBank = BankProfile(
        bankName = "BoursoBank",
        delimiter = ';',
        decimalSeparator = ',',
        groupingSeparator = null,
        dateFormat = "dd/MM/yyyy",
        charset = "UTF-8",
        hasHeader = true,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 0,
        descriptionColumn = 2,
        amountColumn = 6,
    )

    /**
     * Crédit Agricole — CSV export.
     *
     * Assumed layout (';'-separated, header present, Latin-1 encoded):
     * `Date;Libellé;Débit;Crédit`
     * Assumed indices: date = 0, description = 1, debit = 2, credit = 3.
     * Separate debit/credit columns: debit -> negative, credit -> positive. ',' decimals.
     * NEEDS VERIFICATION against a real Crédit Agricole export (layout varies by regional caisse).
     */
    private val creditAgricole = BankProfile(
        bankName = "Crédit Agricole",
        delimiter = ';',
        decimalSeparator = ',',
        groupingSeparator = null,
        dateFormat = "dd/MM/yyyy",
        charset = "ISO-8859-1",
        hasHeader = true,
        amountMode = AmountMode.SEPARATE_DEBIT_CREDIT,
        dateColumn = 0,
        descriptionColumn = 1,
        debitColumn = 2,
        creditColumn = 3,
    )

    /**
     * Revolut — CSV export.
     *
     * Assumed layout (','-separated, header present):
     * `Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance`
     * Assumed indices: date = 3 (Completed Date, a `yyyy-MM-dd HH:mm:ss` datetime), description = 4,
     * amount = 5. Single signed value with '.' decimals.
     * NEEDS VERIFICATION against a real Revolut export.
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
     * Trade Republic — HIGHLY TENTATIVE.
     *
     * Trade Republic mostly ships PDF statements, so no canonical CSV layout is publicly known.
     * Assumed layout (';'-separated, header present): `date;description;amount`
     * Assumed indices: date = 0 (`yyyy-MM-dd`), description = 1, amount = 2. ',' decimals.
     * NEEDS VERIFICATION — this profile is a placeholder and will very likely require editing.
     */
    private val tradeRepublic = BankProfile(
        bankName = "Trade Republic",
        delimiter = ';',
        decimalSeparator = ',',
        groupingSeparator = null,
        dateFormat = "yyyy-MM-dd",
        charset = "UTF-8",
        hasHeader = true,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 0,
        descriptionColumn = 1,
        amountColumn = 2,
    )

    val profiles: List<BankProfile> = listOf(
        boursoBank,
        creditAgricole,
        revolut,
        tradeRepublic,
    )
}
