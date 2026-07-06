package eu.budgetcompanion.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.CategoryType
import eu.budgetcompanion.app.domain.model.MatcherType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomCategoryRuleRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomCategoryRuleRepository
    private var categoryId: Long = 0

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomCategoryRuleRepository(db.categoryRuleDao())
        categoryId = RoomCategoryRepository(db.categoryDao())
            .upsert(Category(name = "Groceries", type = CategoryType.NECESSARY))
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun upsertThenGetById_roundTripsAllMatcherTypesAndEnabledStates() = runTest {
        for (matcherType in MatcherType.values()) {
            for (enabled in listOf(true, false)) {
                val id = repository.upsert(
                    CategoryRule(
                        matcherType = matcherType,
                        pattern = "pattern-$matcherType-$enabled",
                        categoryId = categoryId,
                        priority = 5,
                        enabled = enabled,
                    ),
                )

                val loaded = repository.getById(id)

                assertThat(loaded).isEqualTo(
                    CategoryRule(
                        id = id,
                        matcherType = matcherType,
                        pattern = "pattern-$matcherType-$enabled",
                        categoryId = categoryId,
                        priority = 5,
                        enabled = enabled,
                    ),
                )
            }
        }
    }

    @Test
    fun getById_returnsNullWhenMissing() = runTest {
        assertThat(repository.getById(999L)).isNull()
    }

    @Test
    fun getAllOrderedByPriority_returnsOnlyEnabled_priorityDescThenIdAsc() = runTest {
        val low = repository.upsert(
            CategoryRule(matcherType = MatcherType.KEYWORD, pattern = "a", categoryId = categoryId, priority = 1, enabled = true),
        )
        val highA = repository.upsert(
            CategoryRule(matcherType = MatcherType.KEYWORD, pattern = "b", categoryId = categoryId, priority = 10, enabled = true),
        )
        val highB = repository.upsert(
            CategoryRule(matcherType = MatcherType.KEYWORD, pattern = "c", categoryId = categoryId, priority = 10, enabled = true),
        )
        repository.upsert(
            CategoryRule(matcherType = MatcherType.KEYWORD, pattern = "disabled", categoryId = categoryId, priority = 100, enabled = false),
        )

        val ordered = repository.getAllOrderedByPriority()

        assertThat(ordered.map { it.id }).containsExactly(highA, highB, low).inOrder()
    }

    @Test
    fun getAllOrderedByPriority_excludesDisabledRules() = runTest {
        repository.upsert(
            CategoryRule(matcherType = MatcherType.MERCHANT, pattern = "x", categoryId = categoryId, priority = 1, enabled = false),
        )

        assertThat(repository.getAllOrderedByPriority()).isEmpty()
    }

    @Test
    fun findMerchantRule_matchesEnabledMerchantRuleByExactPattern() = runTest {
        val id = repository.upsert(
            CategoryRule(matcherType = MatcherType.MERCHANT, pattern = "Starbucks", categoryId = categoryId, priority = 1, enabled = true),
        )

        val found = repository.findMerchantRule("Starbucks")

        assertThat(found?.id).isEqualTo(id)
    }

    @Test
    fun findMerchantRule_missReturnsNull() = runTest {
        assertThat(repository.findMerchantRule("Nope")).isNull()
    }

    @Test
    fun findMerchantRule_ignoresDisabledMerchantRules() = runTest {
        repository.upsert(
            CategoryRule(matcherType = MatcherType.MERCHANT, pattern = "Disabled", categoryId = categoryId, priority = 1, enabled = false),
        )

        assertThat(repository.findMerchantRule("Disabled")).isNull()
    }

    @Test
    fun findMerchantRule_ignoresNonMerchantMatcherTypesWithSamePattern() = runTest {
        repository.upsert(
            CategoryRule(matcherType = MatcherType.KEYWORD, pattern = "SamePattern", categoryId = categoryId, priority = 1, enabled = true),
        )

        assertThat(repository.findMerchantRule("SamePattern")).isNull()
    }

    @Test
    fun delete_removesRow() = runTest {
        val id = repository.upsert(
            CategoryRule(matcherType = MatcherType.REGEX, pattern = ".*", categoryId = categoryId, priority = 1, enabled = true),
        )

        repository.delete(id)

        assertThat(repository.getById(id)).isNull()
    }
}
