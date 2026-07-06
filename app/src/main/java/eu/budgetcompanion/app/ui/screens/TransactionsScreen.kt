package eu.budgetcompanion.app.ui.screens

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.budgetcompanion.app.ui.viewmodel.TransactionsViewModel

@Composable
fun TransactionsScreen(viewModel: TransactionsViewModel, modifier: Modifier = Modifier) {
    // TODO(phase-4b): transaction list (per-account + global), category + transfer indicators.
    Text(text = "Transactions", modifier = modifier)
}
