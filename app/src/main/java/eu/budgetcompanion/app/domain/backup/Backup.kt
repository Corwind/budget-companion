package eu.budgetcompanion.app.domain.backup

/** Serializes [BackupData] to/from bytes (JSON). */
interface BackupCodec {
    fun encode(data: BackupData): ByteArray
    /** @throws InvalidBackupException if the bytes are not valid backup JSON. */
    fun decode(bytes: ByteArray): BackupData
}

/**
 * Encrypts/decrypts a backup blob under a user passphrase (Argon2id-derived key + AES-GCM), writing
 * a self-describing container (magic + salt + iv + ciphertext) that carries everything needed to
 * decrypt except the passphrase.
 */
interface BackupCipher {
    fun encrypt(passphrase: CharArray, plaintext: ByteArray): ByteArray

    /** @throws WrongPassphraseException on a bad passphrase; @throws InvalidBackupException on a malformed container. */
    fun decrypt(passphrase: CharArray, container: ByteArray): ByteArray
}

/** The container/JSON was malformed or of an unsupported version. */
class InvalidBackupException(message: String) : Exception(message)

/** The passphrase did not decrypt the container (AES-GCM authentication failed). */
class WrongPassphraseException(message: String = "Wrong backup passphrase") : Exception(message)
