package eu.budgetcompanion.app.domain.backup.usecase

import eu.budgetcompanion.app.domain.backup.BackupData

/** Gathers the current profile's data, serializes and encrypts it into a portable backup blob. */
interface ExportBackupUseCase {
    suspend fun export(passphrase: CharArray): ByteArray
}

/** Decrypts and parses a backup blob into [BackupData], validating the passphrase and version. */
interface ImportBackupUseCase {
    suspend fun decode(container: ByteArray, passphrase: CharArray): BackupData
}

/**
 * Writes [BackupData] into a target profile's (empty) repositories in foreign-key-safe order,
 * preserving ids so cross-references stay valid.
 */
interface RestoreBackupUseCase {
    suspend fun restore(data: BackupData)
}
