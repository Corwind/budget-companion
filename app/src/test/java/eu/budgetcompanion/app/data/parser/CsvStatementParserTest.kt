package eu.budgetcompanion.app.data.parser

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import java.time.LocalDate
import org.junit.Test

class CsvStatementParserTest {

    private val parser = CsvStatementParser()

    private fun signed(
        delimiter: Char = ';',
        decimalSeparator: Char = ',',
        groupingSeparator: Char? = null,
        dateFormat: String = "dd/MM/yyyy",
        charset: String = "UTF-8",
        hasHeader: Boolean = true,
        headerMarker: String? = null,
        sectionTerminator: String? = null,
        currencySymbol: String? = null,
        dateColumn: Int = 0,
        descriptionColumn: Int = 1,
        amountColumn: Int = 2,
    ) = BankProfile(
        bankName = "test",
        delimiter = delimiter,
        decimalSeparator = decimalSeparator,
        groupingSeparator = groupingSeparator,
        dateFormat = dateFormat,
        charset = charset,
        hasHeader = hasHeader,
        headerMarker = headerMarker,
        sectionTerminator = sectionTerminator,
        currencySymbol = currencySymbol,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = dateColumn,
        descriptionColumn = descriptionColumn,
        amountColumn = amountColumn,
    )

    private fun debitCredit(
        delimiter: Char = ';',
        decimalSeparator: Char = ',',
        hasHeader: Boolean = true,
    ) = BankProfile(
        bankName = "test",
        delimiter = delimiter,
        decimalSeparator = decimalSeparator,
        groupingSeparator = null,
        dateFormat = "dd/MM/yyyy",
        charset = "UTF-8",
        hasHeader = hasHeader,
        amountMode = AmountMode.SEPARATE_DEBIT_CREDIT,
        dateColumn = 0,
        descriptionColumn = 1,
        debitColumn = 2,
        creditColumn = 3,
    )

    private fun String.bytes(charset: String = "UTF-8") = toByteArray(charset(charset))

    @Test
    fun `single signed parses positive and negative exact cents`() {
        val csv = """
            date;label;amount
            15/03/2024;Salary;1234,56
            16/03/2024;Groceries;-42,10
        """.trimIndent()

        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(2)
        assertThat(result.transactions[0].date).isEqualTo(LocalDate.of(2024, 3, 15))
        assertThat(result.transactions[0].amountCents).isEqualTo(123456)
        assertThat(result.transactions[0].rawDescription).isEqualTo("Salary")
        assertThat(result.transactions[1].amountCents).isEqualTo(-4210)
    }

    @Test
    fun `european grouping separator is stripped`() {
        val csv = "date;label;amount\n01/01/2024;Rent;-1.234,56"
        val result = parser.parse(csv.bytes(), signed(groupingSeparator = '.'))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions.single().amountCents).isEqualTo(-123456)
    }

    @Test
    fun `whitespace grouping is stripped`() {
        val csv = "date;label;amount\n01/01/2024;Rent;1 234,56"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions.single().amountCents).isEqualTo(123456)
    }

    @Test
    fun `amount is rounded half up including negatives`() {
        val csv = "date;label;amount\n01/01/2024;A;0,125\n02/01/2024;B;-0,125"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions[0].amountCents).isEqualTo(13)
        assertThat(result.transactions[1].amountCents).isEqualTo(-13)
    }

    @Test
    fun `tiny amounts keep exact cents without float error`() {
        val csv = "date;label;amount\n01/01/2024;A;0,10\n02/01/2024;B;0,20"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions.map { it.amountCents }).containsExactly(10L, 20L).inOrder()
    }

    @Test
    fun `dot decimals parse when configured`() {
        val csv = "date,label,amount\n2024-03-15,Coffee,-3.50"
        val result = parser.parse(
            csv.bytes(),
            signed(delimiter = ',', decimalSeparator = '.', dateFormat = "yyyy-MM-dd"),
        )

        assertThat(result.transactions.single().amountCents).isEqualTo(-350)
    }

    @Test
    fun `datetime date pattern yields the local date`() {
        val csv = "date,label,amount\n2023-01-05 12:34:56,Shop,-9.99"
        val result = parser.parse(
            csv.bytes(),
            signed(delimiter = ',', decimalSeparator = '.', dateFormat = "yyyy-MM-dd HH:mm:ss"),
        )

        assertThat(result.transactions.single().date).isEqualTo(LocalDate.of(2023, 1, 5))
    }

    @Test
    fun `debit becomes negative and credit becomes positive`() {
        val csv = "date;label;debit;credit\n01/01/2024;Buy;30,00;\n02/01/2024;Refund;;12,50"
        val result = parser.parse(csv.bytes(), debitCredit())

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions[0].amountCents).isEqualTo(-3000)
        assertThat(result.transactions[1].amountCents).isEqualTo(1250)
    }

    @Test
    fun `debit and credit both blank is an error`() {
        val csv = "date;label;debit;credit\n01/01/2024;Weird;;"
        val result = parser.parse(csv.bytes(), debitCredit())

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors.single().lineNumber).isEqualTo(2)
    }

    @Test
    fun `debit and credit both present is an error`() {
        val csv = "date;label;debit;credit\n01/01/2024;Weird;10,00;5,00"
        val result = parser.parse(csv.bytes(), debitCredit())

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
    }

    @Test
    fun `quoted field may contain the delimiter`() {
        val csv = "date;label;amount\n01/01/2024;\"Shop, Downtown\";-5,00"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions.single().rawDescription).isEqualTo("Shop, Downtown")
        assertThat(result.transactions.single().amountCents).isEqualTo(-500)
    }

    @Test
    fun `doubled quote inside quoted field is a literal quote`() {
        val csv = "date;label;amount\n01/01/2024;\"Say \"\"hi\"\"\";-1,00"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions.single().rawDescription).isEqualTo("Say \"hi\"")
    }

    @Test
    fun `quoted field may contain an embedded newline`() {
        val csv = "date;label;amount\n01/01/2024;\"line1\nline2\";-1,00\n02/01/2024;next;-2,00"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions).hasSize(2)
        assertThat(result.transactions[0].rawDescription).isEqualTo("line1\nline2")
        assertThat(result.transactions[1].rawDescription).isEqualTo("next")
    }

    @Test
    fun `byte order mark is stripped from first field`() {
        val csv = "﻿date;label;amount\n01/01/2024;A;-1,00"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions.single().date).isEqualTo(LocalDate.of(2024, 1, 1))
    }

    @Test
    fun `header is kept when hasHeader is false`() {
        val csv = "01/01/2024;A;-1,00\n02/01/2024;B;-2,00"
        val result = parser.parse(csv.bytes(), signed(hasHeader = false))

        assertThat(result.transactions).hasSize(2)
    }

    @Test
    fun `blank lines are ignored`() {
        val csv = "date;label;amount\n\n01/01/2024;A;-1,00\n\n02/01/2024;B;-2,00\n"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions).hasSize(2)
        assertThat(result.errors).isEmpty()
    }

    @Test
    fun `malformed row is reported with correct line number while valid rows still parse`() {
        val csv = "date;label;amount\n01/01/2024;A;-1,00\n02/01/2024;B;notanumber\n03/01/2024;C;-3,00"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions).hasSize(2)
        assertThat(result.transactions.map { it.amountCents }).containsExactly(-100L, -300L).inOrder()
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors.single().lineNumber).isEqualTo(3)
        assertThat(result.errors.single().rawLine).contains("notanumber")
    }

    @Test
    fun `bad date is reported as an error not thrown`() {
        val csv = "date;label;amount\n99/99/2024;A;-1,00"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
    }

    @Test
    fun `row with too few columns is an error not a crash`() {
        val csv = "date;label;amount\n01/01/2024;OnlyTwo"
        val result = parser.parse(csv.bytes(), signed())

        assertThat(result.transactions).isEmpty()
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors.single().lineNumber).isEqualTo(2)
    }

    @Test
    fun `non utf8 charset is decoded correctly`() {
        val csv = "date;label;amount\n01/01/2024;Café;-1,00"
        val result = parser.parse(csv.bytes("ISO-8859-1"), signed(charset = "ISO-8859-1"))

        assertThat(result.transactions.single().rawDescription).isEqualTo("Café")
    }

    @Test
    fun `currency symbol is stripped before amount parsing`() {
        val csv = "date;label;amount\n01/01/2024;Rent;-€1.234,56"
        val result = parser.parse(csv.bytes(), signed(groupingSeparator = '.', currencySymbol = "€"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions.single().amountCents).isEqualTo(-123456)
    }

    @Test
    fun `section terminator stops parsing before a trailing summary row and further sections`() {
        val csv = listOf(
            "date;label;amount",
            "01/01/2024;A;-1,00",
            "02/01/2024;B;-2,00",
            "Total;;-3,00",
            "date;label;amount",
            "03/01/2024;C;-3,00",
        ).joinToString("\n")
        val result = parser.parse(csv.bytes(), signed(sectionTerminator = "Total;"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(2)
        assertThat(result.transactions.map { it.rawDescription }).containsExactly("A", "B").inOrder()
    }

    @Test
    fun `section terminator with no match leaves all rows intact`() {
        val csv = "date;label;amount\n01/01/2024;A;-1,00\n02/01/2024;B;-2,00"
        val result = parser.parse(csv.bytes(), signed(sectionTerminator = "Total;"))

        assertThat(result.transactions).hasSize(2)
    }

    @Test
    fun `header marker and section terminator combine to bound a table found deep in a larger file`() {
        val csv = listOf(
            "Preamble line one",
            "Preamble line two",
            "date;label;amount",
            "01/01/2024;A;-1,00",
            "Total;;-1,00",
            "Unrelated later section",
            "date;label;amount",
            "02/01/2024;NotIncluded;-2,00",
        ).joinToString("\n")
        val result = parser.parse(csv.bytes(), signed(headerMarker = "date;label;amount", sectionTerminator = "Total;"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(1)
        assertThat(result.transactions.single().rawDescription).isEqualTo("A")
    }

    @Test
    fun `month name date format parses in English regardless of default locale`() {
        val defaultLocale = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.FRENCH)
        try {
            val csv = "date,label,amount\n\"Aug 22, 2023\",Shop,-9.99"
            val result = parser.parse(
                csv.bytes(),
                signed(delimiter = ',', decimalSeparator = '.', dateFormat = "MMM d, yyyy"),
            )

            assertThat(result.errors).isEmpty()
            assertThat(result.transactions.single().date).isEqualTo(LocalDate.of(2023, 8, 22))
        } finally {
            java.util.Locale.setDefault(defaultLocale)
        }
    }
}
