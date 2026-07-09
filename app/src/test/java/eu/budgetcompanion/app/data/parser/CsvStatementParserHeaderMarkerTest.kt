package eu.budgetcompanion.app.data.parser

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import java.time.LocalDate
import org.junit.Test

class CsvStatementParserHeaderMarkerTest {

    private val parser = CsvStatementParser()

    private fun profile(headerMarker: String?, hasHeader: Boolean = true) = BankProfile(
        bankName = "test",
        delimiter = ';',
        decimalSeparator = ',',
        groupingSeparator = null,
        dateFormat = "dd/MM/yyyy",
        charset = "UTF-8",
        hasHeader = hasHeader,
        headerMarker = headerMarker,
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 0,
        descriptionColumn = 1,
        amountColumn = 2,
    )

    private fun String.bytes() = toByteArray(charset("UTF-8"))

    private val fixture = """
        Export généré le 09/07/2026;

        MONSIEUR X
        Compte 12345;

        date;label;amount
        01/01/2024;A;-1,00
        02/01/2024;B;2,50
    """.trimIndent()

    @Test
    fun `preamble and header are skipped leaving only data rows`() {
        val result = parser.parse(fixture.bytes(), profile(headerMarker = "date;label;amount"))

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(2)
        assertThat(result.transactions[0].date).isEqualTo(LocalDate.of(2024, 1, 1))
        assertThat(result.transactions[0].amountCents).isEqualTo(-100)
        assertThat(result.transactions[0].rawDescription).isEqualTo("A")
        assertThat(result.transactions[1].date).isEqualTo(LocalDate.of(2024, 1, 2))
        assertThat(result.transactions[1].amountCents).isEqualTo(250)
        assertThat(result.transactions[1].rawDescription).isEqualTo("B")
    }

    @Test
    fun `header marker takes precedence over hasHeader`() {
        val result = parser.parse(
            fixture.bytes(),
            profile(headerMarker = "date;label;amount", hasHeader = false),
        )

        assertThat(result.errors).isEmpty()
        assertThat(result.transactions).hasSize(2)
    }

    @Test
    fun `marker that never matches leaves the preamble unskipped and reported as errors`() {
        val result = parser.parse(fixture.bytes(), profile(headerMarker = "NEVER MATCHES"))

        // Unlike the matching-marker case, the preamble/header rows are now attempted as data
        // and fail to parse (no valid date), so extra errors show up.
        assertThat(result.errors).isNotEmpty()
        assertThat(result.errors).hasSize(4)
    }
}
