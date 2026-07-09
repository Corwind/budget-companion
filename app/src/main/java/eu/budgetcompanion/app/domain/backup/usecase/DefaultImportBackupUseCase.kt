package eu.budgetcompanion.app.domain.backup.usecase

import eu.budgetcompanion.app.domain.backup.BackupCipher
import eu.budgetcompanion.app.domain.backup.BackupCodec
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.backup.InvalidBackupException

/** Decrypts and parses a backup blob into [BackupData], validating the passphrase and version. */
class DefaultImportBackupUseCase(
    private val codec: BackupCodec,
    private val cipher: BackupCipher,
) : ImportBackupUseCase {

    override suspend fun decode(container: ByteArray, passphrase: CharArray): BackupData {
        val plaintext = cipher.decrypt(passphrase, container)
        val data = codec.decode(plaintext)
        if (data.version > BackupData.CURRENT_VERSION) {
            throw InvalidBackupException("Unsupported backup version ${data.version}")
        }
        return data
    }
}
