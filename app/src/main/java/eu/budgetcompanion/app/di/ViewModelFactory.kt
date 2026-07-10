package eu.budgetcompanion.app.di

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel
import eu.budgetcompanion.app.ui.viewmodel.BackupViewModel
import eu.budgetcompanion.app.ui.viewmodel.CategorySettingsViewModel
import eu.budgetcompanion.app.ui.viewmodel.ImportViewModel
import eu.budgetcompanion.app.ui.viewmodel.ReportsViewModel
import eu.budgetcompanion.app.ui.viewmodel.TransactionsViewModel

/** Builds view models from the app's [AppContainer], wiring their real dependencies. */
class ViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        val viewModel: ViewModel = when (modelClass) {
            AccountsViewModel::class.java ->
                AccountsViewModel(container.accountRepository, container.bankProfileRepository)

            TransactionsViewModel::class.java ->
                TransactionsViewModel(
                    container.transactionRepository,
                    container.categoryRepository,
                    container.categorizeTransactionsUseCase,
                    container.detectTransfersUseCase,
                    container.accountRepository,
                    container.sharedFilterStore,
                    container.confirmTransferUseCase,
                )

            ImportViewModel::class.java ->
                ImportViewModel(
                    container.accountRepository,
                    container.bankProfileRepository,
                    container.importStatementUseCase,
                    container.statementFormatDetector,
                )

            ReportsViewModel::class.java ->
                ReportsViewModel(
                    container.reporting,
                    container.sharedFilterStore,
                    container.accountRepository,
                    container.widgetConfigRepository,
                )

            BackupViewModel::class.java ->
                BackupViewModel(container.exportBackupUseCase)

            CategorySettingsViewModel::class.java ->
                CategorySettingsViewModel(container.categoryRepository, container.deleteCategoryUseCase)

            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
        return viewModel as T
    }
}
