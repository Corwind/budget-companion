package eu.budgetcompanion.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel
import eu.budgetcompanion.app.ui.viewmodel.ImportOutcome
import eu.budgetcompanion.app.ui.viewmodel.ImportViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(
    importViewModel: ImportViewModel,
    accountsViewModel: AccountsViewModel,
    modifier: Modifier = Modifier,
) {
    val importState by importViewModel.uiState.collectAsState()
    val accountsState by accountsViewModel.uiState.collectAsState()
    val context = LocalContext.current

    var selectedAccount by remember { mutableStateOf<Account?>(null) }
    var selectedProfile by remember { mutableStateOf<BankProfile?>(null) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var profileMenuExpanded by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val account = selectedAccount
        val profile = selectedProfile
        if (uri != null && account != null && profile != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "statement.csv"
                importViewModel.import(account.id, fileName, bytes, profile.id)
            }
        }
    }

    // CAMT.053 is structured XML — only an account is needed, no bank profile.
    val camtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val account = selectedAccount
        if (uri != null && account != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "statement.xml"
                importViewModel.importCamt053(account.id, fileName, bytes)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp)) {
        Text(text = "Import", style = MaterialTheme.typography.headlineSmall)

        if (accountsState.accounts.isEmpty()) {
            Text(text = "No accounts yet", modifier = Modifier.padding(top = 16.dp))
            return@Column
        }
        if (importState.bankProfiles.isEmpty()) {
            Text(text = "No bank profiles available", modifier = Modifier.padding(top = 16.dp))
            return@Column
        }

        ExposedDropdownMenuBox(
            expanded = accountMenuExpanded,
            onExpandedChange = { accountMenuExpanded = it },
            modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = selectedAccount?.name ?: "Select account",
                onValueChange = {},
                readOnly = true,
                label = { Text("Account") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
            )
            DropdownMenu(
                expanded = accountMenuExpanded,
                onDismissRequest = { accountMenuExpanded = false },
            ) {
                accountsState.accounts.forEach { account ->
                    DropdownMenuItem(
                        text = { Text(account.name) },
                        onClick = {
                            selectedAccount = account
                            accountMenuExpanded = false
                        },
                    )
                }
            }
        }

        ExposedDropdownMenuBox(
            expanded = profileMenuExpanded,
            onExpandedChange = { profileMenuExpanded = it },
            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = selectedProfile?.bankName ?: "Select bank",
                onValueChange = {},
                readOnly = true,
                label = { Text("Bank profile") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = profileMenuExpanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
            )
            DropdownMenu(
                expanded = profileMenuExpanded,
                onDismissRequest = { profileMenuExpanded = false },
            ) {
                importState.bankProfiles.forEach { profile ->
                    DropdownMenuItem(
                        text = { Text(profile.bankName) },
                        onClick = {
                            selectedProfile = profile
                            profileMenuExpanded = false
                        },
                    )
                }
            }
        }

        Button(
            onClick = {
                launcher.launch(
                    arrayOf(
                        "text/*",
                        "text/csv",
                        "text/comma-separated-values",
                        "application/octet-stream",
                    ),
                )
            },
            enabled = selectedAccount != null && selectedProfile != null,
            modifier = Modifier.padding(top = 16.dp),
        ) {
            Text("Choose CSV")
        }

        Button(
            onClick = {
                camtLauncher.launch(arrayOf("text/xml", "application/xml", "application/octet-stream", "*/*"))
            },
            enabled = selectedAccount != null,
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text("Choose CAMT.053 (XML)")
        }

        importState.lastOutcome?.let { outcome ->
            Card(modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    when (outcome) {
                        is ImportOutcome.Success -> {
                            val result = outcome.result
                            Text(text = "Imported ${result.importedCount} transactions")
                            Text(text = "Duplicates skipped: ${result.duplicateCount}")
                            if (result.parseErrors.isNotEmpty()) {
                                Text(text = "Parse errors: ${result.parseErrors.size}")
                                LazyColumn {
                                    items(result.parseErrors) { error ->
                                        Text(
                                            text = "Line ${error.lineNumber}: ${error.message}",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        }
                        is ImportOutcome.AlreadyImported -> {
                            Text(text = "This file was already imported")
                        }
                        is ImportOutcome.Error -> {
                            Text(text = "Import failed: ${outcome.message}")
                        }
                    }
                }
            }
        }
    }
}
