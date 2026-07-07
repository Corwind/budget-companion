package eu.budgetcompanion.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import eu.budgetcompanion.app.di.ViewModelFactory
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.ui.auth.AuthFlow
import eu.budgetcompanion.app.ui.navigation.BudgetApp
import eu.budgetcompanion.app.ui.theme.BudgetCompanionTheme
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()

    val currentSession = session
    if (currentSession == null) {
        AuthFlow(
            app = app,
            onUnlocked = { profileId, dek ->
                scope.launch { session = app.openSession(profileId, dek) }
            },
        )
    } else {
        BudgetApp(viewModelFactory = ViewModelFactory(currentSession.container))
    }
}
