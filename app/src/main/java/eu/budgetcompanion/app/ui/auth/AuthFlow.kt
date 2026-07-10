package eu.budgetcompanion.app.ui.auth

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Surface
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
import eu.budgetcompanion.app.domain.backup.InvalidBackupException
import eu.budgetcompanion.app.domain.backup.WrongPassphraseException
import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.ui.format.formatEpochMs
import kotlinx.coroutines.launch

private sealed interface AuthScreen {
    data object Picker : AuthScreen
    data object Create : AuthScreen
    data object Restore : AuthScreen
    data class Unlock(val profile: Profile) : AuthScreen
}

@Composable
fun AuthFlow(app: BudgetApplication, onSessionReady: (ProfileSession) -> Unit) {
    val viewModel = remember(app) { SecurityViewModel(app.securityContainer) }
    val profiles by viewModel.profiles.collectAsState()
    var screen by remember { mutableStateOf<AuthScreen>(AuthScreen.Picker) }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    when (val current = screen) {
        is AuthScreen.Picker -> ProfilePickerScreen(
            profiles = profiles,
            onProfileSelected = { profile ->
                viewModel.resetUnlockState()
                screen = AuthScreen.Unlock(profile)
            },
            onNewProfile = { screen = AuthScreen.Create },
            onRestoreFromBackup = { screen = AuthScreen.Restore },
        )

        is AuthScreen.Create -> CreateProfileScreen(
            app = app,
            viewModel = viewModel,
            onSessionReady = onSessionReady,
            onBack = { screen = AuthScreen.Picker },
        )

        is AuthScreen.Restore -> RestoreScreen(
            app = app,
            onSessionReady = onSessionReady,
            onBack = { screen = AuthScreen.Picker },
        )

        is AuthScreen.Unlock -> UnlockScreen(
            app = app,
            viewModel = viewModel,
            profile = current.profile,
            onSessionReady = onSessionReady,
            onBack = { screen = AuthScreen.Picker },
        )
    }
    }
}

@Composable
private fun ProfilePickerScreen(
    profiles: List<Profile>,
    onProfileSelected: (Profile) -> Unit,
    onNewProfile: () -> Unit,
    onRestoreFromBackup: () -> Unit,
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

        OutlinedButton(onClick = onRestoreFromBackup, modifier = Modifier.fillMaxWidth()) {
            Text("Restore from backup")
        }
    }
}

@Composable
private fun CreateProfileScreen(
    app: BudgetApplication,
    viewModel: SecurityViewModel,
    onSessionReady: (ProfileSession) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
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
            onClick = {
                viewModel.createProfile(name, pin.toCharArray()) { profileId, dek ->
                    scope.launch { onSessionReady(app.openSession(profileId, dek)) }
                }
            },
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
    onSessionReady: (ProfileSession) -> Unit,
    onBack: () -> Unit,
) {
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()
    val unlockState by viewModel.unlockState.collectAsState()
    var pin by remember { mutableStateOf("") }

    LaunchedEffect(unlockState) {
        val state = unlockState
        if (state is UnlockUiState.Success) {
            onSessionReady(app.openSession(state.profileId, state.dek))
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
            is UnlockUiState.LockedOut -> Text("Locked out until ${formatEpochMs(state.untilEpochMs)}.")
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
                                onSessionReady(app.openSession(profile.id, dek))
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

@Composable
private fun RestoreScreen(
    app: BudgetApplication,
    onSessionReady: (ProfileSession) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var fileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf<String?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            fileBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            fileName = uri.lastPathSegment?.substringAfterLast('/')
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Restore from backup", style = MaterialTheme.typography.headlineSmall)

        Button(
            onClick = { openDocumentLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(fileName ?: "Choose backup file")
        }

        OutlinedTextField(
            value = passphrase,
            onValueChange = { passphrase = it },
            label = { Text("Backup passphrase") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("New profile name") },
            modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it },
            label = { Text("New PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        error?.let { Text(it) }

        Button(
            onClick = {
                val bytes = fileBytes
                if (bytes != null) {
                    scope.launch {
                        try {
                            error = null
                            val session = app.restoreFromBackup(bytes, passphrase.toCharArray(), name, pin.toCharArray())
                            onSessionReady(session)
                        } catch (e: WrongPassphraseException) {
                            error = e.message ?: "Wrong backup passphrase"
                        } catch (e: InvalidBackupException) {
                            error = e.message ?: "Invalid backup file"
                        } catch (e: Exception) {
                            error = e.message ?: "Restore failed"
                        }
                    }
                }
            },
            enabled = fileBytes != null && passphrase.isNotBlank() && name.isNotBlank() && pin.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Restore")
        }

        TextButton(onClick = onBack) {
            Text("Back")
        }
    }
}
