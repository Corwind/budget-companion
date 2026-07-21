package eu.budgetcompanion.app.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BankProfileTest {

    private fun profile(bankName: String) = BankProfile(
        bankName = bankName,
        delimiter = ',',
        decimalSeparator = '.',
        dateFormat = "yyyy-MM-dd",
        amountMode = AmountMode.SINGLE_SIGNED,
        dateColumn = 0,
        descriptionColumn = 1,
        amountColumn = 2,
    )

    @Test
    fun `Revolut Consolidated displays as Revolut`() {
        assertThat(profile("Revolut Consolidated").displayBankName()).isEqualTo("Revolut")
    }

    @Test
    fun `flat Revolut displays as Revolut`() {
        assertThat(profile("Revolut").displayBankName()).isEqualTo("Revolut")
    }

    @Test
    fun `other banks display unchanged`() {
        assertThat(profile("BoursoBank").displayBankName()).isEqualTo("BoursoBank")
        assertThat(profile("Crédit Agricole").displayBankName()).isEqualTo("Crédit Agricole")
        assertThat(profile("Trade Republic").displayBankName()).isEqualTo("Trade Republic")
    }
}
