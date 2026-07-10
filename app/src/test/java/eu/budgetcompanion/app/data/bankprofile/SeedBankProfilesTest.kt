package eu.budgetcompanion.app.data.bankprofile

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.AmountMode
import org.junit.Test

class SeedBankProfilesTest {

    @Test
    fun `seeds include the target banks and formats`() {
        val names = SeedBankProfiles.profiles.map { it.bankName }
        assertThat(names).containsExactly(
            "BoursoBank",
            "Crédit Agricole",
            "Revolut",
            "Revolut Consolidated",
            "Trade Republic",
        )
    }

    @Test
    fun `every profile is internally consistent with its amount mode`() {
        SeedBankProfiles.profiles.forEach { profile ->
            when (profile.amountMode) {
                AmountMode.SINGLE_SIGNED ->
                    assertThat(profile.amountColumn).isNotNull()

                AmountMode.SEPARATE_DEBIT_CREDIT -> {
                    assertThat(profile.debitColumn).isNotNull()
                    assertThat(profile.creditColumn).isNotNull()
                }
            }
        }
    }

    @Test
    fun `column indices are non negative`() {
        SeedBankProfiles.profiles.forEach { profile ->
            assertThat(profile.dateColumn).isAtLeast(0)
            assertThat(profile.descriptionColumn).isAtLeast(0)
        }
    }
}
