package eu.budgetcompanion.app.di

import eu.budgetcompanion.app.data.backup.DefaultBackupCipher
import eu.budgetcompanion.app.data.backup.DefaultBackupCodec
import eu.budgetcompanion.app.data.categorize.DefaultCategoryRuleEngine
import eu.budgetcompanion.app.data.categorize.DefaultMerchantNormalizer
import eu.budgetcompanion.app.data.classify.NaiveBayesNeedsWantsClassifier
import eu.budgetcompanion.app.data.classify.NaiveBayesTransactionClassifier
import eu.budgetcompanion.app.data.db.AppDatabase
import eu.budgetcompanion.app.data.dedup.DefaultDeduplicator
import eu.budgetcompanion.app.data.parser.CsvStatementParser
import eu.budgetcompanion.app.data.parser.DefaultCamt053Parser
import eu.budgetcompanion.app.data.parser.DefaultStatementFormatDetector
import eu.budgetcompanion.app.data.report.DefaultReporting
import eu.budgetcompanion.app.data.repository.RoomAccountRepository
import eu.budgetcompanion.app.data.repository.RoomBankProfileRepository
import eu.budgetcompanion.app.data.repository.RoomCategoryRepository
import eu.budgetcompanion.app.data.repository.RoomCategoryRuleRepository
import eu.budgetcompanion.app.data.repository.RoomImportBatchRepository
import eu.budgetcompanion.app.data.repository.RoomTransactionRepository
import eu.budgetcompanion.app.data.repository.RoomWidgetConfigRepository
import eu.budgetcompanion.app.data.transfer.DefaultTransferDetector
import eu.budgetcompanion.app.domain.backup.BackupCipher
import eu.budgetcompanion.app.domain.backup.BackupCodec
import eu.budgetcompanion.app.domain.backup.usecase.ExportBackupUseCase
import eu.budgetcompanion.app.domain.backup.usecase.DefaultExportBackupUseCase
import eu.budgetcompanion.app.domain.backup.usecase.DefaultRestoreBackupUseCase
import eu.budgetcompanion.app.domain.backup.usecase.RestoreBackupUseCase
import eu.budgetcompanion.app.domain.categorize.CategoryRuleEngine
import eu.budgetcompanion.app.domain.categorize.MerchantNormalizer
import eu.budgetcompanion.app.domain.classify.NeedsWantsClassifier
import eu.budgetcompanion.app.domain.classify.TransactionClassifier
import eu.budgetcompanion.app.domain.dedup.Deduplicator
import eu.budgetcompanion.app.domain.parser.Camt053Parser
import eu.budgetcompanion.app.domain.parser.StatementFormatDetector
import eu.budgetcompanion.app.domain.parser.StatementParser
import eu.budgetcompanion.app.domain.report.Reporting
import eu.budgetcompanion.app.domain.repository.AccountRepository
import eu.budgetcompanion.app.domain.repository.BankProfileRepository
import eu.budgetcompanion.app.domain.repository.CategoryRepository
import eu.budgetcompanion.app.domain.repository.CategoryRuleRepository
import eu.budgetcompanion.app.domain.repository.ImportBatchRepository
import eu.budgetcompanion.app.domain.repository.TransactionRepository
import eu.budgetcompanion.app.domain.repository.WidgetConfigRepository
import eu.budgetcompanion.app.domain.transfer.TransferDetector
import eu.budgetcompanion.app.domain.usecase.CategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.ConfirmTransferUseCase
import eu.budgetcompanion.app.domain.usecase.CreateRuleFromCorrectionUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultCategorizeTransactionsUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultConfirmTransferUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultCreateRuleFromCorrectionUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultDeleteCategoryUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultDetectTransfersUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultImportStatementUseCase
import eu.budgetcompanion.app.domain.usecase.DefaultSeedDefaultsUseCase
import eu.budgetcompanion.app.domain.usecase.DeleteCategoryUseCase
import eu.budgetcompanion.app.domain.usecase.DetectTransfersUseCase
import eu.budgetcompanion.app.domain.usecase.ImportStatementUseCase
import eu.budgetcompanion.app.domain.usecase.SeedDefaultsUseCase

/**
 * Manually-wired per-profile dependency graph over an already-opened (and, in Phase 5, encrypted)
 * [AppDatabase]. Built by a [eu.budgetcompanion.app.security.ProfileSession] after unlock; every
 * dependency is constructed lazily. This layer is profile-agnostic — it never sees the DEK.
 */
class AppContainer(private val database: AppDatabase) {

    /** Session-scoped, in-memory — resets to defaults on re-lock, unlike everything else here. */
    val sharedFilterStore: SharedFilterStore = SharedFilterStore()

    val accountRepository: AccountRepository by lazy { RoomAccountRepository(database.accountDao()) }
    val transactionRepository: TransactionRepository by lazy { RoomTransactionRepository(database.transactionDao()) }
    val categoryRepository: CategoryRepository by lazy { RoomCategoryRepository(database.categoryDao()) }
    val categoryRuleRepository: CategoryRuleRepository by lazy { RoomCategoryRuleRepository(database.categoryRuleDao()) }
    val importBatchRepository: ImportBatchRepository by lazy { RoomImportBatchRepository(database.importBatchDao()) }
    val bankProfileRepository: BankProfileRepository by lazy { RoomBankProfileRepository(database.bankProfileDao()) }
    val widgetConfigRepository: WidgetConfigRepository by lazy { RoomWidgetConfigRepository(database.widgetConfigDao()) }

    private val statementParser: StatementParser by lazy { CsvStatementParser() }
    private val camt053Parser: Camt053Parser by lazy { DefaultCamt053Parser() }
    val statementFormatDetector: StatementFormatDetector by lazy { DefaultStatementFormatDetector() }
    private val deduplicator: Deduplicator by lazy { DefaultDeduplicator() }
    private val merchantNormalizer: MerchantNormalizer by lazy { DefaultMerchantNormalizer() }
    private val categoryRuleEngine: CategoryRuleEngine by lazy { DefaultCategoryRuleEngine() }
    private val transferDetector: TransferDetector by lazy { DefaultTransferDetector() }
    private val transactionClassifier: TransactionClassifier by lazy { NaiveBayesTransactionClassifier() }
    private val needsWantsClassifier: NeedsWantsClassifier by lazy { NaiveBayesNeedsWantsClassifier() }

    val reporting: Reporting by lazy { DefaultReporting(transactionRepository, categoryRepository) }

    val categorizeTransactionsUseCase: CategorizeTransactionsUseCase by lazy {
        DefaultCategorizeTransactionsUseCase(
            normalizer = merchantNormalizer,
            engine = categoryRuleEngine,
            categoryRuleRepository = categoryRuleRepository,
            transactionRepository = transactionRepository,
            classifier = transactionClassifier,
            needsWantsClassifier = needsWantsClassifier,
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

    val deleteCategoryUseCase: DeleteCategoryUseCase by lazy {
        DefaultDeleteCategoryUseCase(categoryRepository, transactionRepository)
    }

    val importStatementUseCase: ImportStatementUseCase by lazy {
        DefaultImportStatementUseCase(
            parser = statementParser,
            camtParser = camt053Parser,
            deduplicator = deduplicator,
            transactionRepository = transactionRepository,
            importBatchRepository = importBatchRepository,
            normalizer = merchantNormalizer,
            ruleEngine = categoryRuleEngine,
            ruleRepository = categoryRuleRepository,
            detectTransfers = detectTransfersUseCase,
            categorizeTransactions = categorizeTransactionsUseCase,
        )
    }

    val seedDefaultsUseCase: SeedDefaultsUseCase by lazy {
        DefaultSeedDefaultsUseCase(categoryRepository, categoryRuleRepository)
    }

    private val backupCodec: BackupCodec by lazy { DefaultBackupCodec() }
    private val backupCipher: BackupCipher by lazy { DefaultBackupCipher() }

    val exportBackupUseCase: ExportBackupUseCase by lazy {
        DefaultExportBackupUseCase(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            categoryRuleRepository = categoryRuleRepository,
            bankProfileRepository = bankProfileRepository,
            codec = backupCodec,
            cipher = backupCipher,
        )
    }

    val restoreBackupUseCase: RestoreBackupUseCase by lazy {
        DefaultRestoreBackupUseCase(
            accountRepository = accountRepository,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            categoryRuleRepository = categoryRuleRepository,
            bankProfileRepository = bankProfileRepository,
        )
    }
}
