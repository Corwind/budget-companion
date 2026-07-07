package eu.budgetcompanion.app.domain.security.usecase

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DefaultEnableBiometricUseCaseTest {

    private lateinit var keystore: FakeKeystoreKeyWrapper
    private lateinit var repository: FakeProfileRepository
    private lateinit var useCase: DefaultEnableBiometricUseCase
    private var profileId: Long = 0

    @Before
    fun setUp() = runTest {
        keystore = FakeKeystoreKeyWrapper()
        repository = FakeProfileRepository()
        useCase = DefaultEnableBiometricUseCase(keystore, repository)

        val kdf = FakeKdf()
        val keyWrapper = FakeKeyWrapper()
        val salt = ByteArray(16) { 1 }
        val dek = ByteArray(32) { 2 }
        val kek = kdf.deriveKey("1234".toCharArray(), salt, 32)
        profileId = repository.createProfile(name = "Alice", kdfSalt = salt, pinWrappedDek = keyWrapper.wrap(kek, dek))
    }

    @Test
    fun `enable stores the keystore-wrapped dek`() = runTest {
        val dek = ByteArray(32) { 7 }

        useCase.enable(profileId, dek)

        val wrapped = repository.getCredentials(profileId)!!.biometricWrappedDek
        assertThat(wrapped).isNotNull()
        assertThat(keystore.unwrap(wrapped!!)).isEqualTo(dek)
    }
}
