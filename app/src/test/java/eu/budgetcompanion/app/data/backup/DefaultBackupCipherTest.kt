package eu.budgetcompanion.app.data.backup

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.data.security.crypto.AesGcmKeyWrapper
import eu.budgetcompanion.app.data.security.crypto.Argon2idKdf
import eu.budgetcompanion.app.domain.backup.InvalidBackupException
import eu.budgetcompanion.app.domain.backup.WrongPassphraseException
import org.junit.Test

class DefaultBackupCipherTest {

    // Real Argon2id + AES-GCM for end-to-end authenticity; kept to a minimum number of cases since
    // Argon2 is intentionally slow.
    private val cipher = DefaultBackupCipher(kdf = Argon2idKdf(), keyWrapper = AesGcmKeyWrapper())

    private val plaintext = "hello backup world".toByteArray(Charsets.UTF_8)

    @Test
    fun `encrypt then decrypt with the same passphrase returns the exact plaintext`() {
        val container = cipher.encrypt("correct passphrase".toCharArray(), plaintext)

        val decrypted = cipher.decrypt("correct passphrase".toCharArray(), container)

        assertThat(decrypted).isEqualTo(plaintext)
    }

    @Test
    fun `decrypt with a different passphrase throws WrongPassphraseException`() {
        val container = cipher.encrypt("correct passphrase".toCharArray(), plaintext)

        try {
            cipher.decrypt("wrong passphrase".toCharArray(), container)
            throw AssertionError("Expected WrongPassphraseException")
        } catch (expected: WrongPassphraseException) {
            // expected
        }
    }

    @Test
    fun `decrypt of a byte-flipped container throws WrongPassphraseException or InvalidBackupException`() {
        val container = cipher.encrypt("correct passphrase".toCharArray(), plaintext)
        val tampered = container.copyOf()
        tampered[tampered.size - 1] = tampered[tampered.size - 1].inc()

        try {
            cipher.decrypt("correct passphrase".toCharArray(), tampered)
            throw AssertionError("Expected WrongPassphraseException or InvalidBackupException")
        } catch (expected: Exception) {
            assertThat(expected is WrongPassphraseException || expected is InvalidBackupException).isTrue()
        }
    }

    @Test
    fun `decrypt with bad magic throws InvalidBackupException`() {
        val container = cipher.encrypt("correct passphrase".toCharArray(), plaintext)
        val badMagic = container.copyOf()
        badMagic[0] = 'X'.code.toByte()

        try {
            cipher.decrypt("correct passphrase".toCharArray(), badMagic)
            throw AssertionError("Expected InvalidBackupException")
        } catch (expected: InvalidBackupException) {
            // expected
        }
    }

    @Test
    fun `decrypt of a too-short buffer throws InvalidBackupException`() {
        try {
            cipher.decrypt("correct passphrase".toCharArray(), byteArrayOf(1, 2, 3))
            throw AssertionError("Expected InvalidBackupException")
        } catch (expected: InvalidBackupException) {
            // expected
        }
    }

    @Test
    fun `two encrypts of the same plaintext with the same passphrase differ`() {
        val first = cipher.encrypt("correct passphrase".toCharArray(), plaintext)
        val second = cipher.encrypt("correct passphrase".toCharArray(), plaintext)

        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun `decrypt of a container with an out-of-spec salt length throws InvalidBackupException`() {
        val container = cipher.encrypt("correct passphrase".toCharArray(), plaintext)
        // Byte layout: MAGIC(4) + version(1) + saltLen(1) + ...; corrupt the saltLen byte at index 5.
        container[5] = 0
        try {
            cipher.decrypt("correct passphrase".toCharArray(), container)
            throw AssertionError("Expected InvalidBackupException")
        } catch (expected: InvalidBackupException) {
            // expected
        }
    }
}
