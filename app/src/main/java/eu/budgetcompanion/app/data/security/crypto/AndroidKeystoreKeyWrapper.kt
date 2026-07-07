package eu.budgetcompanion.app.data.security.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import eu.budgetcompanion.app.domain.security.KeystoreKeyWrapper
import eu.budgetcompanion.app.domain.security.WrongKeyException
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps/unwraps a profile's DEK with a hardware-backed, biometric-gated AES-GCM key in the Android
 * Keystore. The key requires user authentication and is bound to biometric enrollment; it is usable
 * only within [AUTH_VALIDITY_SECONDS] after a successful [BiometricAuthenticator] prompt, so wrap()
 * and unwrap() must be called right after authenticating. Device-only — cannot run on the JVM.
 */
class AndroidKeystoreKeyWrapper(
    private val keyAlias: String,
) : KeystoreKeyWrapper {

    override fun isAvailable(): Boolean =
        try {
            keyStore().containsAlias(keyAlias) || true
        } catch (e: Exception) {
            false
        }

    override fun wrap(dek: ByteArray): WrappedKey {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(dek)
        return WrappedKey(ciphertext, cipher.iv)
    }

    override fun unwrap(wrapped: WrappedKey): ByteArray {
        val key = existingKey() ?: throw WrongKeyException("No Keystore key for $keyAlias")
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, wrapped.iv))
            cipher.doFinal(wrapped.ciphertext)
        } catch (e: Exception) {
            // Auth not satisfied, key invalidated by new enrollment, or tampered ciphertext.
            throw WrongKeyException(e.message ?: "Keystore unwrap failed")
        }
    }

    private fun getOrCreateKey(): SecretKey = existingKey() ?: createKey()

    private fun existingKey(): SecretKey? =
        (keyStore().getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey

    private fun createKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(AUTH_VALIDITY_SECONDS, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128
        const val AUTH_VALIDITY_SECONDS = 15
    }
}
