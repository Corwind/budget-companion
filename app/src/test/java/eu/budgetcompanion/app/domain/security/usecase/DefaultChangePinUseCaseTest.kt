package eu.budgetcompanion.app.domain.security.usecase

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class DefaultChangePinUseCaseTest {

    private val kdf = FakeKdf()
    private val keyWrapper = FakeKeyWrapper()
    private val fixedNewSalt = ByteArray(16) { 5 }
    private val dek = ByteArray(32) { 7 }

    private suspend fun repoWithProfile(salt: ByteArray, pin: String, repo: FakeProfileRepository): Long {
        val kek = kdf.deriveKey(pin.toCharArray(), salt, 32)
        return repo.createProfile("p", salt, keyWrapper.wrap(kek, dek))
    }

    @Test
    fun `change pin re-wraps the dek under the new pin with a fresh salt`() = runTest {
        val repo = FakeProfileRepository()
        val salt = ByteArray(16) { 9 }
        val id = repoWithProfile(salt, "1234", repo)
        val useCase = DefaultChangePinUseCase(kdf, keyWrapper, repo, randomBytes = { fixedNewSalt.copyOf() })

        val changed = useCase.changePin(id, "1234".toCharArray(), "5678".toCharArray())

        assertThat(changed).isTrue()
        val creds = repo.getCredentials(id)!!
        assertThat(creds.kdfSalt).isEqualTo(fixedNewSalt)
        // The stored wrapping must now open with the NEW pin's derived key, yielding the same DEK.
        val newKek = kdf.deriveKey("5678".toCharArray(), fixedNewSalt, 32)
        assertThat(keyWrapper.unwrap(newKek, creds.pinWrappedDek)).isEqualTo(dek)
    }

    @Test
    fun `change pin with wrong current pin returns false and changes nothing`() = runTest {
        val repo = FakeProfileRepository()
        val salt = ByteArray(16) { 9 }
        val id = repoWithProfile(salt, "1234", repo)
        val before = repo.getCredentials(id)!!
        val useCase = DefaultChangePinUseCase(kdf, keyWrapper, repo, randomBytes = { fixedNewSalt.copyOf() })

        val changed = useCase.changePin(id, "0000".toCharArray(), "5678".toCharArray())

        assertThat(changed).isFalse()
        val after = repo.getCredentials(id)!!
        assertThat(after.kdfSalt).isEqualTo(before.kdfSalt)
        assertThat(after.pinWrappedDek).isEqualTo(before.pinWrappedDek)
    }
}
