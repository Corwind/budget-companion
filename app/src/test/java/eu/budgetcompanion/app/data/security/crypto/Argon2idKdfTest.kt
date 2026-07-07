package eu.budgetcompanion.app.data.security.crypto

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class Argon2idKdfTest {

    private val kdf = Argon2idKdf()

    @Test
    fun `same pin and salt and length yield equal bytes`() {
        val pin = "1234".toCharArray()
        val salt = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val first = kdf.deriveKey(pin.copyOf(), salt, 32)
        val second = kdf.deriveKey(pin.copyOf(), salt, 32)

        assertThat(first).isEqualTo(second)
    }

    @Test
    fun `different pin yields different bytes`() {
        val salt = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val first = kdf.deriveKey("1234".toCharArray(), salt, 32)
        val second = kdf.deriveKey("4321".toCharArray(), salt, 32)

        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun `different salt yields different bytes`() {
        val pin = "1234".toCharArray()

        val first = kdf.deriveKey(pin.copyOf(), byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), 32)
        val second = kdf.deriveKey(pin.copyOf(), byteArrayOf(8, 7, 6, 5, 4, 3, 2, 1), 32)

        assertThat(first).isNotEqualTo(second)
    }

    @Test
    fun `output length is honored`() {
        val pin = "1234".toCharArray()
        val salt = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        val key16 = kdf.deriveKey(pin.copyOf(), salt, 16)
        val key32 = kdf.deriveKey(pin.copyOf(), salt, 32)

        assertThat(key16).hasLength(16)
        assertThat(key32).hasLength(32)
    }

    @Test
    fun `does not mutate the input pin array`() {
        val pin = "1234".toCharArray()
        val salt = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)

        kdf.deriveKey(pin, salt, 32)

        assertThat(pin).isEqualTo("1234".toCharArray())
    }
}
