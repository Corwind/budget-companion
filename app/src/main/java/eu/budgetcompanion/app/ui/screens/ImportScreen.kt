package eu.budgetcompanion.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.displayBankName
import eu.budgetcompanion.app.domain.usecase.ImportProgress
import eu.budgetcompanion.app.ui.viewmodel.ImportOutcome
import eu.budgetcompanion.app.ui.viewmodel.ImportViewModel

private const val CREATE_ACCOUNT_OPTION = "+ Create new account"

/** Human-readable label for the currently-active pipeline step, shown next to a spinner. */
internal fun importProgressLabel(step: ImportProgress): String = when (step) {
    is ImportProgress.CheckingDuplicate -> "Checking for duplicate file"
    is ImportProgress.Parsing -> "Parsing statement"
    is ImportProgress.Deduplicating -> "Checking for duplicate rows"
    is ImportProgress.Persisting -> "Saving transactions"
    is ImportProgress.Categorizing -> "Categorizing transactions"
    is ImportProgress.DetectingTransfers -> "Detecting transfers"
    is ImportProgress.Done, is ImportProgress.Failed -> ""
}

/**
 * Resolves the label for the account dropdown. [candidates] is a snapshot taken at analyze() time
 * (so it never contains an account created afterwards via the inline "+ Create new account" flow);
 * [liveAccounts] is the reactive, always-up-to-date account list and is checked as a fallback so a
 * newly created account still shows as selected.
 */
internal fun resolveAccountName(
    candidates: List<Account>,
    liveAccounts: List<Account>,
    selectedId: Long?,
): String {
    if (selectedId == null) return "Select account"
    return candidates.firstOrNull { it.id == selectedId }?.name
        ?: liveAccounts.firstOrNull { it.id == selectedId }?.name
        ?: "Select account"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(viewModel: ImportViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            if (bytes != null) {
                val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "statement"
                viewModel.analyze(fileName, bytes)
            }
        }
    }

    var showCreateAccountDialog by remember { mutableStateOf(false) }
    var pendingAccountSelection by remember { mutableStateOf<((Long) -> Unit)?>(null) }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp)) {
        Text(text = "Import", style = MaterialTheme.typography.headlineSmall)

        val isImporting = state.progress != null

        state.progress?.let { step ->
            Card(modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    Text(text = "Importing… (${importProgressLabel(step)})", modifier = Modifier.padding(start = 12.dp))
                }
            }
        }

        val detected = state.detected
        if (detected == null) {
            Button(
                onClick = {
                    launcher.launch(
                        arrayOf(
                            "text/*",
                            "text/csv",
                            "text/xml",
                            "application/xml",
                            "application/octet-stream",
                            "*/*",
                        ),
                    )
                },
                modifier = Modifier.padding(top = 16.dp),
            ) {
                Text("Choose statement file")
            }
        } else {
            var selectedAccountId by remember { mutableStateOf(detected.resolvedAccountId) }
            var selectedProfileId by remember { mutableStateOf<Long?>(null) }
            var accountMenuExpanded by remember { mutableStateOf(false) }
            var profileMenuExpanded by remember { mutableStateOf(false) }

            LaunchedEffect(detected) {
                selectedAccountId = detected.resolvedAccountId
                selectedProfileId = null
            }

            Card(modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = "Detected: ${detected.bankLabel}")

                    if (detected.isRecognized) {
                        if (detected.matchedByNumber) {
                            Text(text = "Matched by account number")
                        }

                        val selectedAccountName =
                            resolveAccountName(detected.candidateAccounts, state.accounts, selectedAccountId)

                        ExposedDropdownMenuBox(
                            expanded = accountMenuExpanded,
                            onExpandedChange = { accountMenuExpanded = it },
                            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = selectedAccountName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Account") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded)
                                },
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = accountMenuExpanded,
                                onDismissRequest = { accountMenuExpanded = false },
                            ) {
                                detected.candidateAccounts.forEach { account ->
                                    DropdownMenuItem(
                                        text = { Text(account.name) },
                                        onClick = {
                                            selectedAccountId = account.id
                                            accountMenuExpanded = false
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(CREATE_ACCOUNT_OPTION) },
                                    onClick = {
                                        accountMenuExpanded = false
                                        pendingAccountSelection = { id -> selectedAccountId = id }
                                        showCreateAccountDialog = true
                                    },
                                )
                            }
                        }

                        Button(
                            onClick = { selectedAccountId?.let { viewModel.confirmImport(it) } },
                            enabled = selectedAccountId != null && !isImporting,
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Text("Import")
                        }
                    } else {
                        Text(
                            text = "Couldn't recognize this file — choose a bank and account",
                            modifier = Modifier.padding(top = 8.dp),
                        )

                        val selectedProfileName =
                            state.bankProfiles.firstOrNull { it.id == selectedProfileId }?.displayBankName()
                                ?: "Select bank"
                        val distinctBankProfiles = remember(state.bankProfiles) {
                            state.bankProfiles.distinctBy { it.displayBankName() }
                        }

                        ExposedDropdownMenuBox(
                            expanded = profileMenuExpanded,
                            onExpandedChange = { profileMenuExpanded = it },
                            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = selectedProfileName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Bank") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = profileMenuExpanded)
                                },
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = profileMenuExpanded,
                                onDismissRequest = { profileMenuExpanded = false },
                            ) {
                                distinctBankProfiles.forEach { profile ->
                                    DropdownMenuItem(
                                        text = { Text(profile.displayBankName()) },
                                        onClick = {
                                            selectedProfileId = profile.id
                                            profileMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }

                        val selectedAccountName =
                            resolveAccountName(detected.candidateAccounts, state.accounts, selectedAccountId)

                        ExposedDropdownMenuBox(
                            expanded = accountMenuExpanded,
                            onExpandedChange = { accountMenuExpanded = it },
                            modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = selectedAccountName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Account") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded)
                                },
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = accountMenuExpanded,
                                onDismissRequest = { accountMenuExpanded = false },
                            ) {
                                state.accounts.forEach { account ->
                                    DropdownMenuItem(
                                        text = { Text(account.name) },
                                        onClick = {
                                            selectedAccountId = account.id
                                            accountMenuExpanded = false
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(CREATE_ACCOUNT_OPTION) },
                                    onClick = {
                                        accountMenuExpanded = false
                                        pendingAccountSelection = { id -> selectedAccountId = id }
                                        showCreateAccountDialog = true
                                    },
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val accountId = selectedAccountId
                                val profileId = selectedProfileId
                                if (accountId != null && profileId != null) {
                                    viewModel.import(accountId, detected.fileName, detected.bytes, profileId)
                                }
                            },
                            enabled = selectedAccountId != null && selectedProfileId != null && !isImporting,
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            Text("Import")
                        }
                    }

                    TextButton(
                        onClick = { viewModel.clearDetection() },
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }

        state.lastOutcome?.let { outcome ->
            Card(modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    when (outcome) {
                        is ImportOutcome.Success -> {
                            val result = outcome.result
                            Text(text = "Imported ${result.importedCount}, duplicates ${result.duplicateCount}")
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
                            Text(text = "Already imported")
                        }
                        is ImportOutcome.Error -> {
                            Text(text = outcome.message)
                        }
                    }
                }
            }
        }
    }

    if (showCreateAccountDialog) {
        CreateAccountDialog(
            defaultBankProfileId = state.detected?.profile?.id,
            bankProfiles = state.bankProfiles,
            onDismiss = { showCreateAccountDialog = false },
            onCreate = { name, type, bankProfileId, accountNumber ->
                viewModel.createAccountInline(name, type, bankProfileId, accountNumber) { id ->
                    pendingAccountSelection?.invoke(id)
                    pendingAccountSelection = null
                }
                showCreateAccountDialog = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateAccountDialog(
    defaultBankProfileId: Long?,
    bankProfiles: List<BankProfile>,
    onDismiss: () -> Unit,
    onCreate: (String, AccountType, Long?, String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var accountNumber by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.CHECKING) }
    var typeMenuExpanded by remember { mutableStateOf(false) }
    var selectedBankId by remember { mutableStateOf(defaultBankProfileId) }
    var bankMenuExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create account") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    modifier = Modifier.fillMaxWidth(),
                )

                ExposedDropdownMenuBox(
                    expanded = typeMenuExpanded,
                    onExpandedChange = { typeMenuExpanded = it },
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = type.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenuExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = typeMenuExpanded,
                        onDismissRequest = { typeMenuExpanded = false },
                    ) {
                        AccountType.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.name) },
                                onClick = {
                                    type = option
                                    typeMenuExpanded = false
                                },
                            )
                        }
                    }
                }

                if (bankProfiles.isNotEmpty()) {
                    val selectedBankName = bankProfiles.firstOrNull { it.id == selectedBankId }?.displayBankName()
                        ?: "Select bank"
                    val distinctBankProfiles = remember(bankProfiles) {
                        bankProfiles.distinctBy { it.displayBankName() }
                    }
                    ExposedDropdownMenuBox(
                        expanded = bankMenuExpanded,
                        onExpandedChange = { bankMenuExpanded = it },
                        modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = selectedBankName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Bank") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenuExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = bankMenuExpanded,
                            onDismissRequest = { bankMenuExpanded = false },
                        ) {
                            distinctBankProfiles.forEach { bank ->
                                DropdownMenuItem(
                                    text = { Text(bank.displayBankName()) },
                                    onClick = {
                                        selectedBankId = bank.id
                                        bankMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = it },
                    label = { Text("Account number (optional)") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onCreate(name, type, selectedBankId, accountNumber.takeIf { it.isNotBlank() })
                },
                enabled = name.isNotBlank(),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
