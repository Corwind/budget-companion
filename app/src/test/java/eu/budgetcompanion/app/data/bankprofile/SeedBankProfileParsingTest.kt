package eu.budgetcompanion.app.data.bankprofile

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.parser.CsvStatementParser
import java.time.LocalDate
import org.junit.Test

/**
 * Proves each seed [eu.budgetcompanion.app.domain.model.BankProfile] parses a synthetic fixture in
 * its bank's real export format correctly (all fixture values are synthetic, never real personal
 * data).
 */
class SeedBankProfileParsingTest {

    private val parser = CsvStatementParser()

    private fun profile(bankName: String) = SeedBankProfiles.profiles.first { it.bankName == bankName }

    @Test
    fun `Credit Agricole parses debit and credit rows with preamble skipped`() {
        val fixture = listOf(
            "",
            "Téléchargement du 09/07/2026;",
            "",
            "",
            "MONSIEUR X",
            "Compte ...;",
            "Solde ...;",
            "",
            "Liste des opérations ...;",
            "",
            "Date;Date valeur;Libellé;Débit euros;Crédit euros;",
            "",
            "30/06/2026;30/06/2026;\"Prélèvement\nACME SARL - ref 123\";925,99;;",
            "29/06/2026;29/06/2026;\"Virement reçu\";;1 500,00;",
        ).joinToString("\n")

        val result = parser.parse(fixture.toByteArray(charset("ISO-8859-1")), profile("Crédit Agricole"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(2)

        val debit = result.transactions[0]
        assertThat(debit.date).isEqualTo(LocalDate.of(2026, 6, 30))
        assertThat(debit.amountCents).isEqualTo(-92599)
        assertThat(debit.rawDescription).isEqualTo("Prélèvement\nACME SARL - ref 123")

        val credit = result.transactions[1]
        assertThat(credit.date).isEqualTo(LocalDate.of(2026, 6, 29))
        assertThat(credit.amountCents).isEqualTo(150000)
        assertThat(credit.rawDescription).isEqualTo("Virement reçu")
    }

    @Test
    fun `BoursoBank parses a negative quoted amount with space grouping and a leading BOM`() {
        val fixture = "﻿" + listOf(
            "dateOp;dateVal;label;suggestedLabel;category;categoryParent;amount;comment;accountNum;accountLabel;accountbalance;mark",
            "2026-06-02;2026-06-02;\"VIR Virement\";\"Vir Virement\";\"Virements émis\";\"Virements émis\";\"-1 000,00\";;00040785076;Bourso;;",
        ).joinToString("\n")

        val result = parser.parse(fixture.toByteArray(charset("UTF-8")), profile("BoursoBank"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(1)

        val transaction = result.transactions.single()
        assertThat(transaction.date).isEqualTo(LocalDate.of(2026, 6, 2))
        assertThat(transaction.amountCents).isEqualTo(-100000)
        assertThat(transaction.rawDescription).isEqualTo("VIR Virement")
    }

    @Test
    fun `Revolut parses the completed date and dot decimal amount`() {
        val fixture = listOf(
            "Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance",
            "Card Payment,Current,2026-06-01 21:11:42,2026-06-02 18:23:05,Wafu Ramen Bar,-16.50,0.00,EUR,COMPLETED,64.61",
        ).joinToString("\n")

        val result = parser.parse(fixture.toByteArray(charset("UTF-8")), profile("Revolut"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(1)

        val transaction = result.transactions.single()
        assertThat(transaction.date).isEqualTo(LocalDate.of(2026, 6, 2))
        assertThat(transaction.amountCents).isEqualTo(-1650)
        assertThat(transaction.rawDescription).isEqualTo("Wafu Ramen Bar")
    }

    @Test
    fun `Revolut Consolidated parses the current-account table and stops before other sections`() {
        val fixture = listOf(
            "\"Current Accounts Summaries\",,,,,,,",
            ",,,,,,,",
            "\"Personal Account (EUR)\",,,,,,,",
            ",,,,,,,",
            "\"Current Accounts Transaction Statements\",,,,,,,",
            ",,,,,,,",
            "\"Personal Account (EUR)\",,,,,,,",
            ",,,,,,,",
            "\"Transaction statement\",,,,,,,",
            "Date,Description,Category,\"Money in/out\",Balance,\"Tax withheld\",\"Other taxes\",Fees",
            "\"Jan 1, 2026\",\"Top-up by *****\",\"Top up\",€100.00,€100.00,€0.00,€0.00,€0.00",
            "\"Jan 2, 2026\",Carrefour,Merchant,-€8.90,€91.10,€0.00,€0.00,€0.00",
            "\"Jan 3, 2026\",\"Payment from JOHN DOE\",\"Top up\",\"€2,500.00\",\"€2,591.10\",€0.00,€0.00,€0.00",
            "Total,,,€2591.10,,€0.00,€0.00,€0.33",
            ",,,,,,,",
            "\"Flexible Cash Funds Transaction Statements\",,,,,,,",
            ",,,,,,,",
            "Date,Description,\"Net interest\",,,,,",
            "\"Jan 5, 2026\",Interest,€1.00,,,,,",
        ).joinToString("\n")

        val result = parser.parse(fixture.toByteArray(charset("UTF-8")), profile("Revolut Consolidated"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(3)

        val topUp = result.transactions[0]
        assertThat(topUp.date).isEqualTo(LocalDate.of(2026, 1, 1))
        assertThat(topUp.amountCents).isEqualTo(10000)
        assertThat(topUp.rawDescription).isEqualTo("Top-up by *****")

        val purchase = result.transactions[1]
        assertThat(purchase.date).isEqualTo(LocalDate.of(2026, 1, 2))
        assertThat(purchase.amountCents).isEqualTo(-890)
        assertThat(purchase.rawDescription).isEqualTo("Carrefour")

        val grouped = result.transactions[2]
        assertThat(grouped.date).isEqualTo(LocalDate.of(2026, 1, 3))
        assertThat(grouped.amountCents).isEqualTo(250000)
        assertThat(grouped.rawDescription).isEqualTo("Payment from JOHN DOE")
    }

    @Test
    fun `Trade Republic parses the six decimal amount and quoted columns`() {
        val fixture = listOf(
            "\"datetime\",\"date\",\"account_type\",\"category\",\"type\",\"asset_class\",\"name\",\"symbol\",\"shares\",\"price\",\"amount\",\"fee\",\"tax\",\"currency\",\"original_amount\",\"original_currency\",\"fx_rate\",\"description\",\"transaction_id\",\"counterparty_name\",\"counterparty_iban\",\"payment_reference\",\"mcc_code\"",
            "\"2026-06-01T00:25:03.033906Z\",\"2026-06-01\",\"DEFAULT\",\"CASH\",\"INTEREST_PAYMENT\",\"\",\"\",\"\",\"\",\"\",\"22.080000\",\"\",\"-6.93\",\"EUR\",\"\",\"\",\"\",\"Interest payment\",\"tid\",\"\",\"\",\"\",\"\"",
        ).joinToString("\n")

        val result = parser.parse(fixture.toByteArray(charset("UTF-8")), profile("Trade Republic"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(1)

        val transaction = result.transactions.single()
        assertThat(transaction.date).isEqualTo(LocalDate.of(2026, 6, 1))
        assertThat(transaction.amountCents).isEqualTo(2208)
        assertThat(transaction.rawDescription).isEqualTo("Interest payment")
    }
}
