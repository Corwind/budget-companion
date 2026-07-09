package eu.budgetcompanion.app.domain.backup.usecase

import eu.budgetcompanion.app.data.backup.toDomain
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository

/**
 * Writes [BackupData] into a target profile's (empty) repositories in foreign-key-safe order,
 * preserving ids so cross-references stay valid.
 */
class DefaultRestoreBackupUseCase(
    private val accountRepository: AccountRepository,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val categoryRuleRepository: CategoryRuleRepository,
    private val bankProfileRepository: BankProfileRepository,
) : RestoreBackupUseCase {

    override suspend fun restore(data: BackupData) {
        data.categories.forEach { categoryRepository.upsert(it.toDomain()) }
        data.accounts.forEach { accountRepository.upsert(it.toDomain()) }
        data.bankProfiles.forEach { bankProfileRepository.upsert(it.toDomain()) }
        data.categoryRules.forEach { categoryRuleRepository.upsert(it.toDomain()) }
        transactionRepository.insertAll(data.transactions.map { it.toDomain() })
    }
}
