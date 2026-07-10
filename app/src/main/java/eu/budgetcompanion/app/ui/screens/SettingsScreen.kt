package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import eu.budgetcompanion.app.domain.security.model.Profile
import eu.budgetcompanion.app.security.ProfileSession
import eu.budgetcompanion.app.security.SecurityContainer
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    securityContainer: SecurityContainer,
    session: ProfileSession,
    modifier: Modifier = Modifier,
    onManageCategories: () -> Unit = {},
) {
    val activity = LocalContext.current as FragmentActivity
    val scope = rememberCoroutineScope()

    var profile by remember { mutableStateOf<Profile?>(null) }

    suspend fun refreshProfile() {
        profile = securityContainer.profileRepository.getProfile(session.profileId)
    }

    LaunchedEffect(session.profileId) {
        refreshProfile()
    }

    var name by remember { mutableStateOf("") }
    var renameStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(profile?.id) {
        profile?.let { name = it.name }
    }

    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var pinStatus by remember { mutableStateOf<String?>(null) }

    var biometricStatus by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Profile settings", style = MaterialTheme.typography.headlineSmall)

        Button(onClick = onManageCategories, modifier = Modifier.fillMaxWidth()) {
            Text("Manage categories")
        }

        HorizontalDivider()

        Text("Rename profile", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name") },
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                scope.launch {
                    securityContainer.profileRepository.updateName(session.profileId, name)
                    refreshProfile()
                    renameStatus = "Name saved"
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Save name")
        }
        renameStatus?.let { Text(it) }

        HorizontalDivider()

        Text("Change PIN", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = currentPin,
            onValueChange = { currentPin = it },
            label = { Text("Current PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = newPin,
            onValueChange = { newPin = it },
            label = { Text("New PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = confirmPin,
            onValueChange = { confirmPin = it },
            label = { Text("Confirm new PIN") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                if (newPin.length < 4) {
                    pinStatus = "PIN must be at least 4 digits"
                } else if (newPin != confirmPin) {
                    pinStatus = "New PIN and confirmation do not match"
                } else {
                    scope.launch {
                        val changed = securityContainer.changePinUseCase.changePin(
                            session.profileId,
                            currentPin.toCharArray(),
                            newPin.toCharArray(),
                        )
                        if (changed) {
                            pinStatus = "PIN changed"
                            currentPin = ""
                            newPin = ""
                            confirmPin = ""
                        } else {
                            pinStatus = "Current PIN is incorrect"
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Change PIN")
        }
        pinStatus?.let { Text(it) }

        HorizontalDivider()

        Text("Biometric unlock", style = MaterialTheme.typography.titleMedium)
        val hasBiometric = profile?.hasBiometric ?: false
        if (hasBiometric) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        securityContainer.disableBiometric(session.profileId)
                        refreshProfile()
                        biometricStatus = "Biometric unlock disabled"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Disable biometric unlock")
            }
        } else if (securityContainer.biometricAuthenticator.canAuthenticate(activity)) {
            Button(
                onClick = {
                    scope.launch {
                        val authenticated = securityContainer.biometricAuthenticator.authenticate(
                            activity,
                            "Enable biometric unlock",
                            "Confirm it's you",
                        )
                        if (authenticated) {
                            securityContainer.enableBiometricUseCase.enable(session.profileId, session.dek)
                            refreshProfile()
                            biometricStatus = "Biometric unlock enabled"
                        } else {
                            biometricStatus = "Biometric confirmation failed"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Enable biometric unlock")
            }
        } else {
            Text("Biometric unlock is not available on this device.")
        }
        biometricStatus?.let { Text(it) }
    }
}
