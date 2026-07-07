package eu.budgetcompanion.app.data.security.crypto

import com.google.common.truth.Truth.assertThat
import eu.budgetcompanion.app.domain.security.WrongKeyException
import org.junit.Test

class AesGcmKeyWrapperTest {

    private val wrapper = AesGcmKeyWrapper()

    private fun randomKey(): ByteArray = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }

    @Test
    fun `wrap then unwrap under the same key returns the original dek`() {
        val key = randomKey()
        val dek = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10)

        val wrapped = wrapper.wrap(key, dek)
        val result = wrapper.unwrap(key, wrapped)

        assertThat(result).isEqualTo(dek)
    }

    @Test
    fun `unwrap under a different key throws WrongKeyException`() {
        val key = randomKey()
        val otherKey = randomKey()
        val dek = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val wrapped = wrapper.wrap(key, dek)

        try {
            wrapper.unwrap(otherKey, wrapped)
            throw AssertionError("Expected WrongKeyException")
        } catch (expected: WrongKeyException) {
            // expected
        }
    }

    @Test
    fun `two wraps of the same dek produce different ciphertext and iv`() {
        val key = randomKey()
        val dek = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val first = wrapper.wrap(key, dek)
        val second = wrapper.wrap(key, dek)

        assertThat(first.iv).isNotEqualTo(second.iv)
        assertThat(first.ciphertext).isNotEqualTo(second.ciphertext)
    }

    @Test
    fun `tampering with ciphertext bytes throws WrongKeyException`() {
        val key = randomKey()
        val dek = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val wrapped = wrapper.wrap(key, dek)
        val tamperedCiphertext = wrapped.ciphertext.copyOf()
        tamperedCiphertext[0] = tamperedCiphertext[0].inc()
        val tampered = eu.budgetcompanion.app.domain.security.model.WrappedKey(tamperedCiphertext, wrapped.iv)

        try {
            wrapper.unwrap(key, tampered)
            throw AssertionError("Expected WrongKeyException")
        } catch (expected: WrongKeyException) {
            // expected
        }
    }

    @Test
    fun `iv length is 12 bytes and ciphertext includes the 16-byte gcm tag`() {
        val key = randomKey()
        val dek = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val wrapped = wrapper.wrap(key, dek)

        assertThat(wrapped.iv).hasLength(12)
        assertThat(wrapped.ciphertext).hasLength(dek.size + 16)
    }
}
