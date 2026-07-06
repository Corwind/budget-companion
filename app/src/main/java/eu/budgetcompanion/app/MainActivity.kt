package eu.budgetcompanion.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import eu.budgetcompanion.app.di.ViewModelFactory
import eu.budgetcompanion.app.ui.navigation.BudgetApp
import eu.budgetcompanion.app.ui.theme.BudgetCompanionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val viewModelFactory = ViewModelFactory((application as BudgetApplication).container)
        setContent {
            BudgetCompanionTheme {
                BudgetApp(viewModelFactory = viewModelFactory)
            }
        }
    }
}
