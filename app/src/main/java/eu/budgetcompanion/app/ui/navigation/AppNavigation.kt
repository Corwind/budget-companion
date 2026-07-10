package eu.budgetcompanion.app.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.security.SecurityContainer
import eu.budgetcompanion.app.ui.screens.AccountsScreen
import eu.budgetcompanion.app.ui.screens.BackupScreen
import eu.budgetcompanion.app.ui.screens.CategorySettingsScreen
import eu.budgetcompanion.app.ui.screens.ImportScreen
import eu.budgetcompanion.app.ui.screens.ReportsScreen
import eu.budgetcompanion.app.ui.screens.SettingsScreen
import eu.budgetcompanion.app.ui.screens.TransactionsScreen
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel
import eu.budgetcompanion.app.ui.viewmodel.BackupViewModel
import eu.budgetcompanion.app.ui.viewmodel.CategorySettingsViewModel
import eu.budgetcompanion.app.ui.viewmodel.ImportViewModel
import eu.budgetcompanion.app.ui.viewmodel.ReportsViewModel
import eu.budgetcompanion.app.ui.viewmodel.TransactionsViewModel
import kotlinx.coroutines.launch

enum class Destination(val route: String, val label: String) {
    ACCOUNTS("accounts", "Accounts"),
    TRANSACTIONS("transactions", "Transactions"),
    IMPORT("import", "Import"),
    REPORTS("reports", "Reports"),
    BACKUP("backup", "Backup"),
}

private const val SETTINGS_ROUTE = "settings"
private const val SETTINGS_LABEL = "Profile settings"
private const val CATEGORY_SETTINGS_ROUTE = "category_settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetApp(
    viewModelFactory: ViewModelProvider.Factory,
    securityContainer: SecurityContainer,
    session: ProfileSession,
    onSwitchProfile: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val currentBaseRoute = currentRoute?.substringBefore('?')

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var profileName by remember { mutableStateOf("") }
    LaunchedEffect(session.profileId) {
        profileName = securityContainer.profileRepository.getProfile(session.profileId)?.name.orEmpty()
    }

    val currentLabel = when (currentBaseRoute) {
        SETTINGS_ROUTE -> SETTINGS_LABEL
        CATEGORY_SETTINGS_ROUTE -> "Categories"
        else -> Destination.entries.firstOrNull { it.route == currentBaseRoute }?.label.orEmpty()
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        scope.launch { drawerState.close() }
    }

    fun navigateToTransactionsForAccount(accountId: Long) {
        navController.navigate("transactions?accountId=$accountId")
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Text(
                    text = profileName,
                    modifier = Modifier.padding(16.dp),
                )
                HorizontalDivider()
                Destination.entries.forEach { destination ->
                    NavigationDrawerItem(
                        label = { Text(destination.label) },
                        selected = currentBaseRoute == destination.route,
                        onClick = { navigateTo(destination.route) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                HorizontalDivider()
                NavigationDrawerItem(
                    label = { Text(SETTINGS_LABEL) },
                    selected = currentBaseRoute == SETTINGS_ROUTE,
                    onClick = { navigateTo(SETTINGS_ROUTE) },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
                NavigationDrawerItem(
                    label = { Text("Switch profile") },
                    selected = false,
                    onClick = {
                        scope.launch { drawerState.close() }
                        onSwitchProfile()
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }
        },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(currentLabel) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Filled.Menu, contentDescription = "Open navigation menu")
                        }
                    },
                )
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
                    AccountsScreen(
                        viewModel = viewModel<AccountsViewModel>(factory = viewModelFactory),
                        onAccountClick = { accountId -> navigateToTransactionsForAccount(accountId) },
                    )
                }
                composable(
                    route = "transactions?accountId={accountId}",
                    arguments = listOf(navArgument("accountId") { type = NavType.LongType; defaultValue = -1L }),
                ) { backStackEntry ->
                    val transactionsViewModel = viewModel<TransactionsViewModel>(factory = viewModelFactory)
                    val accountId = backStackEntry.arguments?.getLong("accountId")?.takeIf { it >= 0 }
                    LaunchedEffect(accountId) {
                        if (accountId != null) transactionsViewModel.setAccount(accountId)
                    }
                    TransactionsScreen(viewModel = transactionsViewModel)
                }
                composable(Destination.IMPORT.route) {
                    ImportScreen(viewModel = viewModel<ImportViewModel>(factory = viewModelFactory))
                }
                composable(Destination.REPORTS.route) {
                    ReportsScreen(viewModel = viewModel<ReportsViewModel>(factory = viewModelFactory))
                }
                composable(Destination.BACKUP.route) {
                    BackupScreen(viewModel = viewModel<BackupViewModel>(factory = viewModelFactory))
                }
                composable(SETTINGS_ROUTE) {
                    SettingsScreen(
                        securityContainer = securityContainer,
                        session = session,
                        onManageCategories = { navigateTo(CATEGORY_SETTINGS_ROUTE) },
                    )
                }
                composable(CATEGORY_SETTINGS_ROUTE) {
                    CategorySettingsScreen(viewModel = viewModel<CategorySettingsViewModel>(factory = viewModelFactory))
                }
            }
        }
    }
}
