package eu.budgetcompanion.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import eu.budgetcompanion.app.BudgetApplication
import eu.budgetcompanion.app.domain.security.model.Profile
import kotlinx.coroutines.launch

private sealed interface AuthScreen {
    data object Picker : AuthScreen
    data object Create : AuthScreen
    data class Unlock(val profile: Profile) : AuthScreen
}

@Composable
fun AuthFlow(app: BudgetApplication, onUnlocked: (profileId: Long, dek: ByteArray) -> Unit) {
    val viewModel = remember(app) { SecurityViewModel(app.securityContainer) }
    val profiles by viewModel.profiles.collectAsState()
    var screen by remember { mutableStateOf<AuthScreen>(AuthScreen.Picker) }

    when (val current = screen) {
        is AuthScreen.Picker -> ProfilePickerScreen(
            profiles = profiles,
            onProfileSelected = { profile ->
                viewModel.resetUnlockState()
                screen = AuthScreen.Unlock(profile)
            },
            onNewProfile = { screen = AuthScreen.Create },
        )

        is AuthScreen.Create -> CreateProfileScreen(
            viewModel = viewModel,
            onUnlocked = onUnlocked,
            onBack = { screen = AuthScreen.Picker },
        )

        is AuthScreen.Unlock -> UnlockScreen(
            app = app,
            viewModel = viewModel,
            profile = current.profile,
            onUnlocked = onUnlocked,
            onBack = { screen = AuthScreen.Picker },
        )
    }
}

@Composable
private fun ProfilePickerScreen(
    profiles: List<Profile>,
    onProfileSelected: (Profile) -> Unit,
    onNewProfile: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Who's this?", style = MaterialTheme.typography.headlineSmall)

        if (profiles.isEmpty()) {
            Text("Create your first profile to get started.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(profiles) { profile ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            onClick = { onProfileSelected(profile) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(profile.name)
                        }
                    }
                }
            }
        }

        Button(onClick = onNewProfile, modifier = Modifier.fillMaxWidth()) {
            Text("New profile")
        }
    }
}

@Composable
private fun CreateProfileScreen(
    viewModel: SecurityViewModel,
    onUnlocked: (profileId: Long, dek: ByteArray) -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Create profile", style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it },
            label = { Text("PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        Button(
            onClick = { viewModel.createProfile(name, pin.toCharArray(), onUnlocked) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Create")
        }

        TextButton(onClick = onBack) {
            Text("Back")
        }
    }
}

@Composable
private fun UnlockScreen(
    app: BudgetApplication,
    viewModel: SecurityViewModel,
    profile: Profile,
    onUnlocked: (profileId: Long, dek: ByteArray) -> Unit,
    onBack: () -> Unit,
) {
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()
    val unlockState by viewModel.unlockState.collectAsState()
    var pin by remember { mutableStateOf("") }

    LaunchedEffect(unlockState) {
        val state = unlockState
        if (state is UnlockUiState.Success) {
            onUnlocked(state.profileId, state.dek)
        }
    }

    val canUseBiometric = profile.hasBiometric && app.securityContainer.biometricAuthenticator.canAuthenticate(activity)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Unlock ${profile.name}", style = MaterialTheme.typography.headlineSmall)

        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it },
            label = { Text("PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        when (val state = unlockState) {
            is UnlockUiState.WrongPin -> Text("Wrong PIN. ${state.remainingBeforeLockout} attempts left.")
            is UnlockUiState.LockedOut -> Text("Locked out until ${state.untilEpochMs}.")
            is UnlockUiState.Wiped -> Text("This profile has been wiped after too many failed attempts.")
            else -> Unit
        }

        Button(
            onClick = { viewModel.unlockWithPin(profile.id, pin.toCharArray()) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Unlock")
        }

        if (canUseBiometric) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        val authenticated = app.securityContainer.biometricAuthenticator.authenticate(
                            activity = activity,
                            title = "Unlock ${profile.name}",
                            subtitle = "Use your biometric credential",
                        )
                        if (authenticated) {
                            val dek = app.securityContainer.unlockWithBiometricUseCase.unlock(profile.id)
                            if (dek != null) {
                                onUnlocked(profile.id, dek)
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Use biometrics")
            }
        }

        TextButton(onClick = onBack) {
            Text("Back")
        }
    }
}
