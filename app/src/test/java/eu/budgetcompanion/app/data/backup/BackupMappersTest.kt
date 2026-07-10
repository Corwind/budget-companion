package eu.budgetcompanion.app.data.backup

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.AmountMode
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.domain.model.CategoryRule
import eu.budgetcompanion.app.domain.model.MatcherType
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.Transaction
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Test

class BackupMappersTest {

    @Test
    fun `account round-trips for every account type`() {
        for (type in AccountType.entries) {
            val account = Account(id = 7, name = "Checking", type = type, currency = "USD")

            assertThat(account.toBackup().toDomain()).isEqualTo(account)
        }
    }

    @Test
    fun `category round-trips with null and non-null parentId`() {
        val withParent = Category(id = 3, name = "Groceries", color = "#111111", parentId = 1)
        val withoutParent = Category(id = 4, name = "Groceries", color = "#111111", parentId = null)

        assertThat(withParent.toBackup().toDomain()).isEqualTo(withParent)
        assertThat(withoutParent.toBackup().toDomain()).isEqualTo(withoutParent)
    }

    @Test
    fun `category rule round-trips for every matcher type, enabled and disabled`() {
        for (matcherType in MatcherType.entries) {
            for (enabled in listOf(true, false)) {
                val rule = CategoryRule(
                    id = 5,
                    matcherType = matcherType,
                    pattern = "pattern",
                    categoryId = 2,
                    priority = 10,
                    enabled = enabled,
                )

                assertThat(rule.toBackup().toDomain()).isEqualTo(rule)
            }
        }
    }

    @Test
    fun `bank profile round-trips with single-signed amount mode and grouping separator`() {
        val profile = BankProfile(
            id = 9,
            bankName = "Bank A",
            delimiter = ';',
            decimalSeparator = ',',
            groupingSeparator = '.',
            dateFormat = "dd/MM/yyyy",
            charset = "UTF-8",
            hasHeader = true,
            amountMode = AmountMode.SINGLE_SIGNED,
            dateColumn = 0,
            descriptionColumn = 1,
            amountColumn = 2,
            debitColumn = null,
            creditColumn = null,
        )

        assertThat(profile.toBackup().toDomain()).isEqualTo(profile)
    }

    @Test
    fun `bank profile round-trips with separate debit-credit mode and no grouping separator`() {
        val profile = BankProfile(
            id = 10,
            bankName = "Bank B",
            delimiter = '\t',
            decimalSeparator = '.',
            groupingSeparator = null,
            dateFormat = "yyyy-MM-dd",
            charset = "ISO-8859-1",
            hasHeader = false,
            amountMode = AmountMode.SEPARATE_DEBIT_CREDIT,
            dateColumn = 0,
            descriptionColumn = 1,
            amountColumn = null,
            debitColumn = 2,
            creditColumn = 3,
        )

        assertThat(profile.toBackup().toDomain()).isEqualTo(profile)
    }

    @Test
    fun `bank profile round-trips a header marker, section terminator and currency symbol`() {
        val profile = BankProfile(
            id = 11,
            bankName = "Bank C",
            delimiter = ',',
            decimalSeparator = '.',
            groupingSeparator = ',',
            dateFormat = "MMM d, yyyy",
            charset = "UTF-8",
            headerMarker = "Date,Description,Category,",
            sectionTerminator = "Total,",
            currencySymbol = "€",
            amountMode = AmountMode.SINGLE_SIGNED,
            dateColumn = 0,
            descriptionColumn = 1,
            amountColumn = 3,
        )

        assertThat(profile.toBackup().toDomain()).isEqualTo(profile)
    }

    @Test
    fun `transaction round-trips a negative signed amount with no category and no needsWantsTag`() {
        val transaction = Transaction(
            id = 11,
            accountId = 1,
            date = LocalDate.of(2026, 1, 15),
            amountCents = -4599,
            rawDescription = "Grocery store",
            normalizedMerchant = null,
            categoryId = null,
            needsWantsTag = null,
            isTransfer = false,
            transferPairId = null,
            sourceBatchId = null,
            dedupKey = "dedup-1",
        )

        assertThat(transaction.toBackup().toDomain()).isEqualTo(transaction)
    }

    @Test
    fun `transaction round-trips a transfer with a transferPairId, a category and a needsWantsTag`() {
        val transaction = Transaction(
            id = 12,
            accountId = 2,
            date = LocalDate.of(2026, 2, 1),
            amountCents = 10000,
            rawDescription = "Transfer in",
            normalizedMerchant = "SAVINGS",
            categoryId = 6,
            needsWantsTag = NeedsWants.NEEDS,
            isTransfer = true,
            transferPairId = 13,
            sourceBatchId = 8,
            dedupKey = "dedup-2",
        )

        assertThat(transaction.toBackup().toDomain()).isEqualTo(transaction)
    }

    @Test
    fun `transaction round-trips a non-null bookedAt`() {
        val transaction = Transaction(
            id = 13,
            accountId = 1,
            date = LocalDate.of(2026, 3, 4),
            bookedAt = LocalDateTime.of(2026, 3, 4, 9, 30, 15),
            amountCents = -500,
            rawDescription = "Card payment",
            dedupKey = "dedup-3",
        )

        assertThat(transaction.toBackup().toDomain()).isEqualTo(transaction)
    }

    @Test
    fun `transaction round-trips a null bookedAt`() {
        val transaction = Transaction(
            id = 14,
            accountId = 1,
            date = LocalDate.of(2026, 3, 4),
            bookedAt = null,
            amountCents = -500,
            rawDescription = "Card payment",
            dedupKey = "dedup-4",
        )

        assertThat(transaction.toBackup().toDomain()).isEqualTo(transaction)
    }

    @Test
    fun `transaction round-trips categoryManuallySet and needsWantsManuallySet true`() {
        val transaction = Transaction(
            id = 15,
            accountId = 1,
            date = LocalDate.of(2026, 3, 4),
            amountCents = -500,
            rawDescription = "Card payment",
            needsWantsTag = NeedsWants.WANTS,
            dedupKey = "dedup-5",
            categoryManuallySet = true,
            needsWantsManuallySet = true,
        )

        val restored = transaction.toBackup().toDomain()
        assertThat(restored).isEqualTo(transaction)
        assertThat(restored.categoryManuallySet).isTrue()
        assertThat(restored.needsWantsManuallySet).isTrue()
    }

    @Test
    fun `transaction round-trips categoryManuallySet and needsWantsManuallySet false`() {
        val transaction = Transaction(
            id = 16,
            accountId = 1,
            date = LocalDate.of(2026, 3, 4),
            amountCents = -500,
            rawDescription = "Card payment",
            dedupKey = "dedup-6",
            categoryManuallySet = false,
            needsWantsManuallySet = false,
        )

        val restored = transaction.toBackup().toDomain()
        assertThat(restored).isEqualTo(transaction)
        assertThat(restored.categoryManuallySet).isFalse()
        assertThat(restored.needsWantsManuallySet).isFalse()
    }
}
