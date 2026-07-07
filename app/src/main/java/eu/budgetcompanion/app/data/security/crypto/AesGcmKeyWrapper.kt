package eu.budgetcompanion.app.data.security.crypto

import eu.budgetcompanion.app.domain.security.KeyWrapper
import eu.budgetcompanion.app.domain.security.WrongKeyException
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Wraps/unwraps a DEK under a raw AES key using AES-GCM authenticated encryption. */
class AesGcmKeyWrapper : KeyWrapper {

    private val secureRandom = SecureRandom()

    override fun wrap(key: ByteArray, dek: ByteArray): WrappedKey {
        val iv = ByteArray(IV_LENGTH_BYTES)
        secureRandom.nextBytes(iv)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(dek)

        return WrappedKey(ciphertext, iv)
    }

    override fun unwrap(key: ByteArray, wrapped: WrappedKey): ByteArray {
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_LENGTH_BITS, wrapped.iv),
            )
            return cipher.doFinal(wrapped.ciphertext)
        } catch (e: javax.crypto.BadPaddingException) {
            // GCM tag mismatch (AEADBadTagException) = wrong key.
            throw WrongKeyException()
        } catch (e: javax.crypto.IllegalBlockSizeException) {
            // Malformed / truncated ciphertext from a corrupt or tampered registry blob.
            throw WrongKeyException()
        }
    }

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_LENGTH_BYTES = 12
        const val TAG_LENGTH_BITS = 128
    }
}
