package eu.budgetcompanion.app.data.parser

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.parser.StatementFormat
import org.junit.Test

class DefaultStatementFormatDetectorTest {

    private val detector = DefaultStatementFormatDetector()

    private fun ByteArray.detect() = detector.detect(this)

    @Test
    fun `detects Crédit Agricole and extracts the account number from the preamble`() {
        val csv = """
            Téléchargement du 09/07/2026;
            Compte de Dépôt carte n° 96420847243;
            Liste des opérations;
            Date;Date valeur;Libellé;Débit euros;Crédit euros;
            30/06/2026;30/06/2026;"Achat";10,00;;
        """.trimIndent().toByteArray(Charsets.ISO_8859_1)

        val result = csv.detect()

        assertThat(result).isInstanceOf(StatementFormat.Csv::class.java)
        result as StatementFormat.Csv
        assertThat(result.profile.bankName).isEqualTo("Crédit Agricole")
        assertThat(result.accountNumber).isEqualTo("96420847243")
    }

    @Test
    fun `detects BoursoBank and extracts the account number column`() {
        val csv = "﻿" + """
            dateOp;dateVal;label;suggestedLabel;category;categoryParent;amount;comment;accountNum;accountLabel;accountbalance;mark
            2026-06-02;2026-06-02;"VIR";"Vir";"Virements";"Virements";"-1 000,00";;00040785076;Bourso;;
        """.trimIndent()
        val result = csv.toByteArray(Charsets.UTF_8).detect()

        assertThat(result).isInstanceOf(StatementFormat.Csv::class.java)
        result as StatementFormat.Csv
        assertThat(result.profile.bankName).isEqualTo("BoursoBank")
        assertThat(result.accountNumber).isEqualTo("00040785076")
    }

    @Test
    fun `detects Revolut with no account number`() {
        val csv = """
            Type,Product,Started Date,Completed Date,Description,Amount,Fee,Currency,State,Balance
            Card Payment,Current,2026-06-01 21:11:42,2026-06-02 18:23:05,Shop,-16.50,0.00,EUR,COMPLETED,64.61
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val result = csv.detect()

        assertThat(result).isInstanceOf(StatementFormat.Csv::class.java)
        result as StatementFormat.Csv
        assertThat(result.profile.bankName).isEqualTo("Revolut")
        assertThat(result.accountNumber).isNull()
    }

    @Test
    fun `detects Revolut Consolidated and not the flat Revolut format`() {
        val csv = """
            "Current Accounts Summaries",,,,,,,
            "Current Accounts Transaction Statements",,,,,,,
            Date,Description,Category,"Money in/out",Balance,"Tax withheld","Other taxes",Fees
            "Jan 1, 2026","Shop",Merchant,-€8.90,€91.10,€0.00,€0.00,€0.00
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val result = csv.detect()

        assertThat(result).isInstanceOf(StatementFormat.Csv::class.java)
        result as StatementFormat.Csv
        assertThat(result.profile.bankName).isEqualTo("Revolut Consolidated")
        assertThat(result.accountNumber).isNull()
    }

    @Test
    fun `detects Trade Republic`() {
        val csv = """
            "datetime","date","account_type","category","type","asset_class","name","symbol","shares","price","amount","fee","tax","currency","original_amount","original_currency","fx_rate","description","transaction_id","counterparty_name","counterparty_iban","payment_reference","mcc_code"
            "2026-06-01T00:25:03Z","2026-06-01","DEFAULT","CASH","INTEREST_PAYMENT","","","","","","22.080000","","","EUR","","","","Interest","tid","","","",""
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val result = csv.detect()

        assertThat(result).isInstanceOf(StatementFormat.Csv::class.java)
        assertThat((result as StatementFormat.Csv).profile.bankName).isEqualTo("Trade Republic")
    }

    @Test
    fun `detects CAMT_053 xml`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Document xmlns="urn:iso:std:iso:20022:tech:xsd:camt.053.001.02">
              <BkToCstmrStmt><Stmt></Stmt></BkToCstmrStmt>
            </Document>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        assertThat(xml.detect()).isEqualTo(StatementFormat.Camt053)
    }

    @Test
    fun `unrecognized content`() {
        val result = "just some,random,text\nnot a statement".toByteArray().detect()
        assertThat(result).isEqualTo(StatementFormat.Unrecognized)
    }
}
