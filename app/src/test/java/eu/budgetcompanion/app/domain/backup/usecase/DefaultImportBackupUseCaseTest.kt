package eu.budgetcompanion.app.domain.backup.usecase

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.backup.BackupCipher
import eu.budgetcompanion.app.domain.backup.BackupCodec
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.backup.InvalidBackupException
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

private class DecodeOnlyCodec(private val toDecode: BackupData) : BackupCodec {
    override fun encode(data: BackupData): ByteArray = error("not used")

    override fun decode(bytes: ByteArray): BackupData = toDecode
}

private class DecryptOnlyCipher(private val expectedContainer: ByteArray, private val decrypted: ByteArray) : BackupCipher {
    override fun encrypt(passphrase: CharArray, plaintext: ByteArray): ByteArray = error("not used")

    override fun decrypt(passphrase: CharArray, container: ByteArray): ByteArray {
        assertThat(container).isEqualTo(expectedContainer)
        return decrypted
    }
}

class DefaultImportBackupUseCaseTest {

    private val container = "container".toByteArray()
    private val plaintext = "plaintext".toByteArray()

    private lateinit var goodData: BackupData

    @Before
    fun setUp() {
        goodData = BackupData(
            version = BackupData.CURRENT_VERSION,
            exportedAtEpochMs = 1L,
            accounts = emptyList(),
            categories = emptyList(),
            categoryRules = emptyList(),
            bankProfiles = emptyList(),
            transactions = emptyList(),
        )
    }

    @Test
    fun `decode returns the decoded backup data for a good blob`() = runTest {
        val useCase = DefaultImportBackupUseCase(
            codec = DecodeOnlyCodec(goodData),
            cipher = DecryptOnlyCipher(container, plaintext),
        )

        val result = useCase.decode(container, "secret".toCharArray())

        assertThat(result).isEqualTo(goodData)
    }

    @Test
    fun `decode with a version above CURRENT throws InvalidBackupException`() = runTest {
        val futureData = goodData.copy(version = BackupData.CURRENT_VERSION + 1)
        val useCase = DefaultImportBackupUseCase(
            codec = DecodeOnlyCodec(futureData),
            cipher = DecryptOnlyCipher(container, plaintext),
        )

        try {
            useCase.decode(container, "secret".toCharArray())
            throw AssertionError("Expected InvalidBackupException")
        } catch (expected: InvalidBackupException) {
            // expected
        }
    }
}
