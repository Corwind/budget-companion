package eu.budgetcompanion.app.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import eu.budgetcompanion.app.ui.screens.AccountsScreen
import eu.budgetcompanion.app.ui.screens.BackupScreen
import eu.budgetcompanion.app.ui.screens.ImportScreen
import eu.budgetcompanion.app.ui.screens.ReportsScreen
import eu.budgetcompanion.app.ui.screens.TransactionsScreen
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel
import eu.budgetcompanion.app.ui.viewmodel.BackupViewModel
import eu.budgetcompanion.app.ui.viewmodel.ImportViewModel
import eu.budgetcompanion.app.ui.viewmodel.ReportsViewModel
import eu.budgetcompanion.app.ui.viewmodel.TransactionsViewModel

enum class Destination(val route: String, val label: String) {
    ACCOUNTS("accounts", "Accounts"),
    TRANSACTIONS("transactions", "Transactions"),
    IMPORT("import", "Import"),
    REPORTS("reports", "Reports"),
    BACKUP("backup", "Backup"),
}

@Composable
fun BudgetApp(viewModelFactory: ViewModelProvider.Factory) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Text(destination.label.first().toString()) },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Destination.ACCOUNTS.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(Destination.ACCOUNTS.route) {
                AccountsScreen(viewModel = viewModel<AccountsViewModel>(factory = viewModelFactory))
            }
            composable(Destination.TRANSACTIONS.route) {
                TransactionsScreen(viewModel = viewModel<TransactionsViewModel>(factory = viewModelFactory))
            }
            composable(Destination.IMPORT.route) {
                ImportScreen(
                    importViewModel = viewModel<ImportViewModel>(factory = viewModelFactory),
                    accountsViewModel = viewModel<AccountsViewModel>(factory = viewModelFactory),
                )
            }
            composable(Destination.REPORTS.route) {
                ReportsScreen(viewModel = viewModel<ReportsViewModel>(factory = viewModelFactory))
            }
            composable(Destination.BACKUP.route) {
                BackupScreen(viewModel = viewModel<BackupViewModel>(factory = viewModelFactory))
            }
        }
    }
}
