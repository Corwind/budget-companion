package eu.budgetcompanion.app.data.seed

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SeedCategoriesTest {

    @Test
    fun categories_haveUniqueNonBlankNamesAndDefaultIds() {
        assertThat(SeedCategories.categories).isNotEmpty()
        SeedCategories.categories.forEach {
            assertThat(it.id).isEqualTo(0L)
            assertThat(it.name).isNotEmpty()
        }
        assertThat(SeedCategories.categories.map { it.name })
            .containsNoDuplicates()
    }

    @Test
    fun categories_haveNonBlankColors() {
        SeedCategories.categories.forEach {
            assertThat(it.color).matches("^#[0-9A-Fa-f]{6}$")
        }
    }

    @Test
    fun categories_haveExpectedNames() {
        val names = SeedCategories.categories.map { it.name }

        assertThat(names).containsExactly(
            "Rent/Mortgage", "Groceries", "Utilities", "Transport", "Health/Pharmacy", "Insurance",
            "Telecom", "Subscriptions", "Dining", "Leisure", "Savings", "Income/Salary",
        )
    }
}
