package eu.budgetcompanion.app.domain.security

import eu.budgetcompanion.app.domain.security.model.WrappedKey

/**
 * Derives a key-encryption key from a PIN and a per-profile salt. Deterministic: the same
 * (pin, salt, length) always yields the same key. Implemented with a memory-hard KDF (Argon2id).
 */
interface Kdf {
    fun deriveKey(pin: CharArray, salt: ByteArray, keyLengthBytes: Int): ByteArray
}

/** Thrown when unwrapping fails authentication — i.e. the wrong key (wrong PIN) was supplied. */
class WrongKeyException(message: String = "Key unwrap failed") : Exception(message)

/** Wraps/unwraps a DEK under a symmetric key using authenticated encryption (AES-GCM). */
interface KeyWrapper {
    fun wrap(key: ByteArray, dek: ByteArray): WrappedKey

    /** @throws WrongKeyException if the ciphertext fails authentication under [key]. */
    fun unwrap(key: ByteArray, wrapped: WrappedKey): ByteArray
}

/**
 * Wraps/unwraps a DEK using a hardware-backed, biometric-gated Android Keystore key. The real
 * implementation is device-only (Phase 5b); unlocking requires a prior BiometricPrompt auth.
 */
interface KeystoreKeyWrapper {
    fun isAvailable(): Boolean
    fun wrap(dek: ByteArray): WrappedKey
    /** @throws WrongKeyException if biometric auth has not released the Keystore key. */
    fun unwrap(wrapped: WrappedKey): ByteArray
}
