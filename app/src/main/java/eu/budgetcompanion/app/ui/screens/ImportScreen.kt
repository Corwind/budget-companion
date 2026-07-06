package eu.budgetcompanion.app.ui.screens

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel
import eu.budgetcompanion.app.ui.viewmodel.ImportViewModel

@Composable
fun ImportScreen(
    importViewModel: ImportViewModel,
    accountsViewModel: AccountsViewModel,
    modifier: Modifier = Modifier,
) {
    // TODO(phase-4b): pick account + bank profile, choose a CSV via SAF, import, show outcome.
    Text(text = "Import", modifier = modifier)
}
