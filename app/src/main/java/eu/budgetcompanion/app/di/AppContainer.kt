package eu.budgetcompanion.app.di

import android.content.Context
import eu.budgetcompanion.app.data.categorize.DefaultCategoryRuleEngine
import eu.budgetcompanion.app.data.categorize.DefaultMerchantNormalizer
import eu.budgetcompanion.app.data.db.DatabaseProvider
import eu.budgetcompanion.app.data.dedup.DefaultDeduplicator
import eu.budgetcompanion.app.data.parser.CsvStatementParser
import eu.budgetcompanion.app.data.report.DefaultReporting
import eu.budgetcompanion.app.data.repository.RoomAccountRepository
import eu.budgetcompanion.app.data.repository.RoomBankProfileRepository
import eu.budgetcompanion.app.data.repository.RoomCategoryRepository
import eu.budgetcompanion.app.data.repository.RoomCategoryRuleRepository
import eu.budgetcompanion.app.data.repository.RoomImportBatchRepository
import eu.budgetcompanion.app.data.repository.RoomTransactionRepository
import eu.budgetcompanion.app.data.transfer.DefaultTransferDetector
import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.parser.StatementParser
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.ImportBatchRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.transfer.TransferDetector
import eu.budgetcompanion.app.domain.usecase.CategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.ConfirmTransferUseCase
import eu.budgetcompanion.app.domain.usecase.CreateRuleFromCorrectionUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultCategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultConfirmTransferUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultCreateRuleFromCorrectionUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultDetectTransfersUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultImportStatementUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultSeedDefaultsUseCase
import eu.budgetcompanion.app.domain.usecase.DetectTransfersUseCase
import eu.budgetcompanion.app.domain.usecase.ImportStatementUseCase
import eu.budgetcompanion.app.domain.usecase.SeedDefaultsUseCase

/**
 * Manually-wired application dependency graph, built once from a [Context] and held by
 * [eu.budgetcompanion.app.BudgetApplication]. Every dependency is constructed lazily on first
 * access.
 */
class AppContainer(context: Context) {

    private val database by lazy { DatabaseProvider.build(context.applicationContext) }

    val accountRepository: AccountRepository by lazy { RoomAccountRepository(database.accountDao()) }
    val transactionRepository: TransactionRepository by lazy { RoomTransactionRepository(database.transactionDao()) }
    val categoryRepository: CategoryRepository by lazy { RoomCategoryRepository(database.categoryDao()) }
    val categoryRuleRepository: CategoryRuleRepository by lazy { RoomCategoryRuleRepository(database.categoryRuleDao()) }
    val importBatchRepository: ImportBatchRepository by lazy { RoomImportBatchRepository(database.importBatchDao()) }
    val bankProfileRepository: BankProfileRepository by lazy { RoomBankProfileRepository(database.bankProfileDao()) }

    private val statementParser: StatementParser by lazy { CsvStatementParser() }
    private val deduplicator: Deduplicator by lazy { DefaultDeduplicator() }
    private val merchantNormalizer: MerchantNormalizer by lazy { DefaultMerchantNormalizer() }
    private val categoryRuleEngine: CategoryRuleEngine by lazy { DefaultCategoryRuleEngine() }
    private val transferDetector: TransferDetector by lazy { DefaultTransferDetector() }

    val reporting: Reporting by lazy { DefaultReporting(transactionRepository, categoryRepository) }

    val categorizeTransactionsUseCase: CategorizeTransactionsUseCase by lazy {
        DefaultCategorizeTransactionsUseCase(
            normalizer = merchantNormalizer,
            engine = categoryRuleEngine,
            categoryRuleRepository = categoryRuleRepository,
            transactionRepository = transactionRepository,
        )
    }

    val detectTransfersUseCase: DetectTransfersUseCase by lazy {
        DefaultDetectTransfersUseCase(
            detector = transferDetector,
            transactionRepository = transactionRepository,
        )
    }

    val confirmTransferUseCase: ConfirmTransferUseCase by lazy {
        DefaultConfirmTransferUseCase(transactionRepository)
    }

    val createRuleFromCorrectionUseCase: CreateRuleFromCorrectionUseCase by lazy {
        DefaultCreateRuleFromCorrectionUseCase(
            normalizer = merchantNormalizer,
            categoryRuleRepository = categoryRuleRepository,
        )
    }

    val importStatementUseCase: ImportStatementUseCase by lazy {
        DefaultImportStatementUseCase(
            parser = statementParser,
            deduplicator = deduplicator,
            transactionRepository = transactionRepository,
            importBatchRepository = importBatchRepository,
            normalizer = merchantNormalizer,
            ruleEngine = categoryRuleEngine,
            ruleRepository = categoryRuleRepository,
            detectTransfers = detectTransfersUseCase,
        )
    }

    val seedDefaultsUseCase: SeedDefaultsUseCase by lazy {
        DefaultSeedDefaultsUseCase(categoryRepository, categoryRuleRepository)
    }
}
