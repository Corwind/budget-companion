package eu.budgetcompanion.app.ui.screens

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel

@Composable
fun AccountsScreen(viewModel: AccountsViewModel, modifier: Modifier = Modifier) {
    // TODO(phase-4b): account list + add-account UI.
    Text(text = "Accounts", modifier = modifier)
}
