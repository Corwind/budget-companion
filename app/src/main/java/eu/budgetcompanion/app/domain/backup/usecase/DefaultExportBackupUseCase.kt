package eu.budgetcompanion.app.domain.backup.usecase

import eu.budgetcompanion.app.data.backup.toBackup
import eu.budgetcompanion.app.domain.backup.BackupCipher
import eu.budgetcompanion.app.domain.backup.BackupCodec
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

/** Gathers the current profile's data, serializes and encrypts it into a portable backup blob. */
class DefaultExportBackupUseCase(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val categoryRuleRepository: CategoryRuleRepository,
    private val bankProfileRepository: BankProfileRepository,
    private val codec: BackupCodec,
    private val cipher: BackupCipher,
    private val now: () -> Long = System::currentTimeMillis,
) : ExportBackupUseCase {

    override suspend fun export(passphrase: CharArray): ByteArray {
        val accounts = accountRepository.getAll()
        val transactions = accounts.flatMap { transactionRepository.getByAccount(it.id) }

        val data = BackupData(
            version = BackupData.CURRENT_VERSION,
            exportedAtEpochMs = now(),
            accounts = accounts.map { it.toBackup() },
            categories = categoryRepository.getAll().map { it.toBackup() },
            categoryRules = categoryRuleRepository.getAll().map { it.toBackup() },
            bankProfiles = bankProfileRepository.getAll().map { it.toBackup() },
            transactions = transactions.map { it.toBackup() },
        )

        return cipher.encrypt(passphrase, codec.encode(data))
    }
}
