package eu.budgetcompanion.app.data.backup

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.backup.BackupAccount
import eu.budgetcompanion.app.domain.backup.BackupBankProfile
import eu.budgetcompanion.app.domain.backup.BackupCategory
import eu.budgetcompanion.app.domain.backup.BackupCategoryRule
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.backup.BackupTransaction
import eu.budgetcompanion.app.domain.backup.InvalidBackupException
import org.junit.Test

class DefaultBackupCodecTest {

    private val codec = DefaultBackupCodec()

    private fun sampleData(): BackupData = BackupData(
        exportedAtEpochMs = 1_700_000_000_000L,
        accounts = listOf(
            BackupAccount(id = 1, name = "Checking", type = "CHECKING", currency = "EUR"),
            BackupAccount(id = 2, name = "Savings", type = "SAVINGS", currency = "USD"),
        ),
        categories = listOf(
            BackupCategory(id = 1, name = "Groceries", type = "NECESSARY", parentId = null),
            BackupCategory(id = 2, name = "Snacks", type = "UNNECESSARY", parentId = 1),
        ),
        categoryRules = listOf(
            BackupCategoryRule(id = 1, matcherType = "KEYWORD", pattern = "carrefour", categoryId = 1, priority = 10, enabled = true),
            BackupCategoryRule(id = 2, matcherType = "REGEX", pattern = "^amzn.*", categoryId = 2, priority = 5, enabled = false),
        ),
        bankProfiles = listOf(
            BackupBankProfile(
                id = 1,
                bankName = "BNP",
                delimiter = ";",
                decimalSeparator = ",",
                groupingSeparator = null,
                dateFormat = "dd/MM/yyyy",
                charset = "UTF-8",
                hasHeader = true,
                amountMode = "SINGLE_SIGNED",
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = 2,
                debitColumn = null,
                creditColumn = null,
            ),
            BackupBankProfile(
                id = 2,
                bankName = "SG",
                delimiter = ",",
                decimalSeparator = ".",
                groupingSeparator = " ",
                dateFormat = "yyyy-MM-dd",
                charset = "ISO-8859-1",
                hasHeader = false,
                amountMode = "SEPARATE_DEBIT_CREDIT",
                dateColumn = 0,
                descriptionColumn = 1,
                amountColumn = null,
                debitColumn = 2,
                creditColumn = 3,
            ),
        ),
        transactions = listOf(
            BackupTransaction(
                id = 1,
                accountId = 1,
                dateEpochDay = 19_000,
                amountCents = -1234,
                rawDescription = "CARREFOUR PARIS",
                normalizedMerchant = "Carrefour",
                categoryId = 1,
                isTransfer = false,
                transferPairId = null,
                sourceBatchId = 1,
                dedupKey = "abc123",
            ),
            BackupTransaction(
                id = 2,
                accountId = 2,
                dateEpochDay = 19_001,
                amountCents = 5000,
                rawDescription = "TRANSFER IN",
                normalizedMerchant = null,
                categoryId = null,
                isTransfer = true,
                transferPairId = 1,
                sourceBatchId = null,
                dedupKey = "def456",
            ),
        ),
    )

    @Test
    fun `encode then decode round trips to the original BackupData`() {
        val data = sampleData()

        val decoded = codec.decode(codec.encode(data))

        assertThat(decoded).isEqualTo(data)
    }

    @Test
    fun `decode of non-JSON bytes throws InvalidBackupException`() {
        try {
            codec.decode("not json at all".toByteArray())
            throw AssertionError("Expected InvalidBackupException")
        } catch (expected: InvalidBackupException) {
            // expected
        }
    }

    @Test
    fun `decode of truncated bytes throws InvalidBackupException`() {
        val truncated = codec.encode(sampleData()).let { it.copyOfRange(0, it.size / 2) }

        try {
            codec.decode(truncated)
            throw AssertionError("Expected InvalidBackupException")
        } catch (expected: InvalidBackupException) {
            // expected
        }
    }

    @Test
    fun `decode ignores unknown JSON fields`() {
        val json = codec.encode(sampleData()).toString(Charsets.UTF_8)
        val withUnknownField = json.replaceFirst("{", "{\"unknownField\":\"whatever\",")

        val decoded = codec.decode(withUnknownField.toByteArray(Charsets.UTF_8))

        assertThat(decoded).isEqualTo(sampleData())
    }
}
