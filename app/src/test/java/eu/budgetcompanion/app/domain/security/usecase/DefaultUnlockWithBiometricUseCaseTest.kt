package eu.budgetcompanion.app.domain.security.usecase

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DefaultUnlockWithBiometricUseCaseTest {

    private lateinit var keystore: FakeKeystoreKeyWrapper
    private lateinit var repository: FakeProfileRepository
    private lateinit var useCase: DefaultUnlockWithBiometricUseCase
    private var profileId: Long = 0

    @Before
    fun setUp() = runTest {
        keystore = FakeKeystoreKeyWrapper()
        repository = FakeProfileRepository()
        useCase = DefaultUnlockWithBiometricUseCase(keystore, repository)

        val kdf = FakeKdf()
        val keyWrapper = FakeKeyWrapper()
        val salt = ByteArray(16) { 1 }
        val dek = ByteArray(32) { 2 }
        val kek = kdf.deriveKey("1234".toCharArray(), salt, 32)
        profileId = repository.createProfile(name = "Alice", kdfSalt = salt, pinWrappedDek = keyWrapper.wrap(kek, dek))
    }

    @Test
    fun `returns the dek when available and enrolled`() = runTest {
        val biometricDek = ByteArray(32) { 9 }
        DefaultEnableBiometricUseCase(keystore, repository).enable(profileId, biometricDek)

        val result = useCase.unlock(profileId)

        assertThat(result).isEqualTo(biometricDek)
    }

    @Test
    fun `returns null when keystore is unavailable`() = runTest {
        val biometricDek = ByteArray(32) { 9 }
        DefaultEnableBiometricUseCase(keystore, repository).enable(profileId, biometricDek)
        keystore.setAvailable(false)

        val result = useCase.unlock(profileId)

        assertThat(result).isNull()
    }

    @Test
    fun `returns null when not enrolled`() = runTest {
        val result = useCase.unlock(profileId)

        assertThat(result).isNull()
    }

    @Test
    fun `returns null for unknown profile`() = runTest {
        val result = useCase.unlock(999L)

        assertThat(result).isNull()
    }
}
