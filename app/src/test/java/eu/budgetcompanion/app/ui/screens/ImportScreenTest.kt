package eu.budgetcompanion.app.ui.screens

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import org.junit.Test

class ImportScreenTest {

    private val checking = Account(id = 5, name = "Checking", type = AccountType.CHECKING, bankProfileId = 1L)

    @Test
    fun `resolves name from the analyze-time candidate snapshot`() {
        val name = resolveAccountName(candidates = listOf(checking), liveAccounts = emptyList(), selectedId = 5L)
        assertThat(name).isEqualTo("Checking")
    }

    @Test
    fun `falls back to the live account list when the id was created after the snapshot was taken`() {
        // Simulates creating an account inline: the candidates snapshot (taken at analyze() time)
        // doesn't contain it yet, but the reactive live account list does.
        val newlyCreated = Account(id = 42, name = "New checking", type = AccountType.CHECKING, bankProfileId = 1L)
        val name = resolveAccountName(
            candidates = listOf(checking),
            liveAccounts = listOf(checking, newlyCreated),
            selectedId = 42L,
        )
        assertThat(name).isEqualTo("New checking")
    }

    @Test
    fun `prefers the candidate snapshot over the live list when both contain the id`() {
        val liveButStale = Account(id = 5, name = "Renamed elsewhere", type = AccountType.CHECKING, bankProfileId = 1L)
        val name = resolveAccountName(
            candidates = listOf(checking),
            liveAccounts = listOf(liveButStale),
            selectedId = 5L,
        )
        assertThat(name).isEqualTo("Checking")
    }

    @Test
    fun `returns placeholder when no id is selected`() {
        val name = resolveAccountName(candidates = listOf(checking), liveAccounts = listOf(checking), selectedId = null)
        assertThat(name).isEqualTo("Select account")
    }

    @Test
    fun `returns placeholder when the id is not found anywhere`() {
        val name = resolveAccountName(candidates = listOf(checking), liveAccounts = listOf(checking), selectedId = 999L)
        assertThat(name).isEqualTo("Select account")
    }
}
