package eu.budgetcompanion.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import eu.budgetcompanion.app.di.ViewModelFactory
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.ui.auth.AuthFlow
import eu.budgetcompanion.app.ui.navigation.BudgetApp
import eu.budgetcompanion.app.ui.theme.BudgetCompanionTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BudgetCompanionTheme {
                AppRoot(app = application as BudgetApplication)
            }
        }
    }
}

@Composable
fun AppRoot(app: BudgetApplication) {
    var session by remember { mutableStateOf<ProfileSession?>(null) }

    val currentSession = session
    if (currentSession == null) {
        AuthFlow(
            app = app,
            onSessionReady = { session = it },
        )
    } else {
        BudgetApp(
            viewModelFactory = ViewModelFactory(currentSession.container),
            securityContainer = app.securityContainer,
            session = currentSession,
            sharedFilterStore = currentSession.container.sharedFilterStore,
            onSwitchProfile = { session = null },
        )
    }
}
