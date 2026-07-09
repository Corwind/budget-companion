package eu.budgetcompanion.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import eu.budgetcompanion.app.domain.backup.usecase.ExportBackupUseCase

/** Produces the encrypted backup blob for the current profile; the screen writes it to a SAF file. */
class BackupViewModel(
    private val exportBackupUseCase: ExportBackupUseCase,
) : ViewModel() {

    /** Serializes + encrypts the current profile's data under [passphrase]. */
    suspend fun buildBackup(passphrase: CharArray): ByteArray = exportBackupUseCase.export(passphrase)
}
