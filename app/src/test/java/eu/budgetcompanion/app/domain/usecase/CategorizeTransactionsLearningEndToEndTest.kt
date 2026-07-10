package eu.budgetcompanion.app.domain.usecase

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.categorize.DefaultCategoryRuleEngine
import eu.budgetcompanion.app.data.categorize.DefaultMerchantNormalizer
import eu.budgetcompanion.app.data.classify.NaiveBayesNeedsWantsClassifier
import eu.budgetcompanion.app.data.classify.NaiveBayesTransactionClassifier
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.data.repository.RoomAccountRepository
import eu.budgetcompanion.app.data.repository.RoomTransactionRepository
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Real Room DB + real [NaiveBayesTransactionClassifier] + real [DefaultCategorizeTransactionsUseCase]
 * wired together (no fakes for the persistence or classifier layers), reproducing the exact scenario
 * from the bug report: a user manually recategorizes a handful of transactions into a category that
 * disagrees with a much larger set of already-categorized transactions for textually-similar
 * merchants, then expects a new, similar transaction to follow the manual (corrected) signal rather
 * than the stale majority.
 */
@RunWith(RobolectricTestRunner::class)
class CategorizeTransactionsLearningEndToEndTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: RoomTransactionRepository
    private lateinit var useCase: DefaultCategorizeTransactionsUseCase
    private var accountId: Long = 0

    private val restaurantCategoryId = 1L
    private val fastFoodCategoryId = 2L

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomTransactionRepository(db.transactionDao())
        accountId = RoomAccountRepository(db.accountDao())
            .upsert(Account(name = "Checking", type = AccountType.CHECKING))
        useCase = DefaultCategorizeTransactionsUseCase(
            normalizer = DefaultMerchantNormalizer(),
            engine = DefaultCategoryRuleEngine(),
            categoryRuleRepository = FakeCategoryRuleRepository(rules = emptyList()),
            transactionRepository = repository,
            classifier = NaiveBayesTransactionClassifier(),
            needsWantsClassifier = NaiveBayesNeedsWantsClassifier(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun manualOverridesIntoAMinorityCategoryOutweighAStaleAutoCategorizedMajority() = runTest {
        // 10 previously auto-categorized "McDonald's" transactions, all sitting in Restaurant.
        val autoAssigned = (1..10).map { i ->
            Transaction(
                accountId = accountId,
                date = LocalDate.of(2026, 1, i),
                amountCents = -1250,
                rawDescription = "ACHAT CB MCDONALD PARIS $i",
                categoryId = restaurantCategoryId,
                categoryManuallySet = false,
                dedupKey = "auto-$i",
            )
        }
        repository.insertAll(autoAssigned)

        // The user notices 3 of them are wrong and manually recategorizes them as Fast Food.
        val manuallyCorrected = (11..13).map { i ->
            Transaction(
                accountId = accountId,
                date = LocalDate.of(2026, 1, i),
                amountCents = -1250,
                rawDescription = "ACHAT CB MCDONALD LYON $i",
                categoryId = fastFoodCategoryId,
                categoryManuallySet = true,
                dedupKey = "manual-$i",
            )
        }
        repository.insertAll(manuallyCorrected)

        // A brand-new, never-categorized McDonald's transaction shows up.
        val newTransactionId = repository.insertAll(
            listOf(
                Transaction(
                    accountId = accountId,
                    date = LocalDate.of(2026, 1, 20),
                    amountCents = -1250,
                    rawDescription = "ACHAT CB MCDONALD NICE 20",
                    categoryId = null,
                    categoryManuallySet = false,
                    dedupKey = "new-1",
                ),
            ),
        ).single()

        useCase.categorizeUncategorized(accountId)

        val reloaded = repository.getByAccount(accountId).single { it.id == newTransactionId }
        assertThat(reloaded.categoryId).isEqualTo(fastFoodCategoryId)
    }

    @Test
    fun trainingIncludesManuallyCategorizedRowsAsHighSignalExamples() = runTest {
        // Only manual examples exist (never any auto-categorized ones) for a brand-new merchant —
        // if getAllCategorized() excluded manually-set rows, there would be no training data at all
        // and the classifier could never learn this category.
        val manualOnly = (1..6).map { i ->
            Transaction(
                accountId = accountId,
                date = LocalDate.of(2026, 2, i),
                amountCents = -900,
                rawDescription = "ACHAT CB NETFLIX COM $i",
                categoryId = fastFoodCategoryId,
                categoryManuallySet = true,
                dedupKey = "netflix-$i",
            )
        }
        repository.insertAll(manualOnly)

        val newTransactionId = repository.insertAll(
            listOf(
                Transaction(
                    accountId = accountId,
                    date = LocalDate.of(2026, 2, 20),
                    amountCents = -900,
                    rawDescription = "ACHAT CB NETFLIX COM 20",
                    categoryId = null,
                    categoryManuallySet = false,
                    dedupKey = "netflix-new",
                ),
            ),
        ).single()

        useCase.categorizeUncategorized(accountId)

        val reloaded = repository.getByAccount(accountId).single { it.id == newTransactionId }
        assertThat(reloaded.categoryId).isEqualTo(fastFoodCategoryId)
    }
}
