package eu.budgetcompanion.app.ui.screens

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eu.budgetcompanion.app.ui.viewmodel.ReportsViewModel

@Composable
fun ReportsScreen(viewModel: ReportsViewModel, modifier: Modifier = Modifier) {
    // TODO(phase-4b): period summary, monthly/annual, category + necessary breakdown (BarChart).
    Text(text = "Reports", modifier = modifier)
}
