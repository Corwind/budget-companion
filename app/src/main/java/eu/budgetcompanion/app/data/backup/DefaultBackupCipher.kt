package eu.budgetcompanion.app.data.backup

import eu.budgetcompanion.app.data.security.crypto.AesGcmKeyWrapper
import eu.budgetcompanion.app.data.security.crypto.Argon2idKdf
import eu.budgetcompanion.app.domain.backup.BackupCipher
import eu.budgetcompanion.app.domain.backup.InvalidBackupException
import eu.budgetcompanion.app.domain.backup.WrongPassphraseException
import eu.budgetcompanion.app.domain.security.Kdf
import eu.budgetcompanion.app.domain.security.KeyWrapper
import eu.budgetcompanion.app.domain.security.WrongKeyException
import eu.budgetcompanion.app.domain.security.model.WrappedKey
import java.security.SecureRandom
import java.util.Arrays

/**
 * Encrypts/decrypts a backup blob under a passphrase, writing a self-describing container:
 * MAGIC(4) + version(1) + saltLen(1) + salt + ivLen(1) + iv + ciphertext.
 */
class DefaultBackupCipher(
    private val kdf: Kdf = Argon2idKdf(),
    private val keyWrapper: KeyWrapper = AesGcmKeyWrapper(),
    private val randomBytes: (Int) -> ByteArray = { size ->
        ByteArray(size).also { SecureRandom().nextBytes(it) }
    },
    private val saltLength: Int = 16,
) : BackupCipher {

    override fun encrypt(passphrase: CharArray, plaintext: ByteArray): ByteArray {
        val salt = randomBytes(saltLength)
        val key = kdf.deriveKey(passphrase, salt, KEY_LENGTH_BYTES)
        try {
            val wrapped = keyWrapper.wrap(key, plaintext)
            return MAGIC +
                byteArrayOf(VERSION) +
                byteArrayOf(salt.size.toByte()) +
                salt +
                byteArrayOf(wrapped.iv.size.toByte()) +
                wrapped.iv +
                wrapped.ciphertext
        } finally {
            Arrays.fill(key, 0)
        }
    }

    override fun decrypt(passphrase: CharArray, container: ByteArray): ByteArray {
        var offset = 0

        fun require(condition: Boolean) {
            if (!condition) throw InvalidBackupException("Malformed backup container")
        }

        require(container.size >= MAGIC.size + 2)
        require(container.copyOfRange(0, MAGIC.size).contentEquals(MAGIC))
        offset += MAGIC.size

        val version = container[offset]
        require(version == VERSION)
        offset += 1

        val saltLen = container[offset].toInt() and 0xFF
        require(saltLen == saltLength)
        offset += 1
        require(container.size >= offset + saltLen + 1)
        val salt = container.copyOfRange(offset, offset + saltLen)
        offset += saltLen

        val ivLen = container[offset].toInt() and 0xFF
        require(ivLen == IV_LENGTH_BYTES)
        offset += 1
        require(container.size >= offset + ivLen)
        val iv = container.copyOfRange(offset, offset + ivLen)
        offset += ivLen

        val ciphertext = container.copyOfRange(offset, container.size)

        val key = kdf.deriveKey(passphrase, salt, KEY_LENGTH_BYTES)
        try {
            return keyWrapper.unwrap(key, WrappedKey(ciphertext, iv))
        } catch (e: WrongKeyException) {
            throw WrongPassphraseException()
        } catch (e: Exception) {
            // Any other crypto failure means a corrupt container, not a valid wrong-passphrase case.
            throw InvalidBackupException("Corrupt backup container")
        } finally {
            Arrays.fill(key, 0)
        }
    }

    private companion object {
        val MAGIC = byteArrayOf('B'.code.toByte(), 'K'.code.toByte(), 'P'.code.toByte(), '1'.code.toByte())
        const val VERSION: Byte = 1
        const val KEY_LENGTH_BYTES = 32
        const val IV_LENGTH_BYTES = 12
    }
}
