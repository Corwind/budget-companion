package eu.budgetcompanion.app.data.seed

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.CategoryType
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
    fun categories_haveExpectedNamesAndTypes() {
        val byName = SeedCategories.categories.associateBy { it.name }

        assertThat(byName.getValue("Rent/Mortgage").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Groceries").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Utilities").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Transport").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Health/Pharmacy").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Insurance").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Telecom").type).isEqualTo(CategoryType.NECESSARY)
        assertThat(byName.getValue("Subscriptions").type).isEqualTo(CategoryType.UNNECESSARY)
        assertThat(byName.getValue("Dining").type).isEqualTo(CategoryType.UNNECESSARY)
        assertThat(byName.getValue("Leisure").type).isEqualTo(CategoryType.UNNECESSARY)
        assertThat(byName.getValue("Savings").type).isEqualTo(CategoryType.SAVINGS)
        assertThat(byName.getValue("Income/Salary").type).isEqualTo(CategoryType.INCOME)
    }
}
