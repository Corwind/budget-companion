package eu.budgetcompanion.app.domain.security.usecase

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DefaultCreateProfileUseCaseTest {

    private lateinit var kdf: FakeKdf
    private lateinit var keyWrapper: FakeKeyWrapper
    private lateinit var repository: FakeProfileRepository
    private lateinit var useCase: DefaultCreateProfileUseCase

    @Before
    fun setUp() {
        kdf = FakeKdf()
        keyWrapper = FakeKeyWrapper()
        repository = FakeProfileRepository()
        useCase = DefaultCreateProfileUseCase(
            kdf = kdf,
            keyWrapper = keyWrapper,
            repository = repository,
            randomBytes = { size -> ByteArray(size) { i -> (i + 1).toByte() } },
        )
    }

    @Test
    fun `create returns profile with no biometric enrolled`() = runTest {
        val profile = useCase.create("Alice", "1234".toCharArray())

        assertThat(profile.name).isEqualTo("Alice")
        assertThat(profile.hasBiometric).isFalse()
        assertThat(profile.id).isGreaterThan(0L)
    }

    @Test
    fun `create wraps a fresh dek under the pin-derived key and stores it`() = runTest {
        val profile = useCase.create("Alice", "1234".toCharArray())

        val credentials = repository.getCredentials(profile.id)
        assertThat(credentials).isNotNull()

        val kek = kdf.deriveKey("1234".toCharArray(), credentials!!.kdfSalt, 32)
        val dek = keyWrapper.unwrap(kek, credentials.pinWrappedDek)
        assertThat(dek).hasLength(32)
    }

    @Test
    fun `create produces distinct salts and deks per invocation with real randomness`() = runTest {
        val realUseCase = DefaultCreateProfileUseCase(kdf, keyWrapper, repository)

        val first = realUseCase.create("Alice", "1234".toCharArray())
        val second = realUseCase.create("Bob", "5678".toCharArray())

        val firstCreds = repository.getCredentials(first.id)!!
        val secondCreds = repository.getCredentials(second.id)!!

        assertThat(firstCreds.kdfSalt.contentEquals(secondCreds.kdfSalt)).isFalse()
        assertThat(firstCreds.pinWrappedDek.ciphertext.contentEquals(secondCreds.pinWrappedDek.ciphertext)).isFalse()
    }
}
