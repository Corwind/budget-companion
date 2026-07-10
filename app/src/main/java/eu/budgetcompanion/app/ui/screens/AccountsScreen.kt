package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.model.Account
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.domain.model.displayBankName
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(
    viewModel: AccountsViewModel,
    modifier: Modifier = Modifier,
    onAccountClick: (Long) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    var editingAccount by remember { mutableStateOf<Account?>(null) }
    var showAddAccountDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = { showAddAccountDialog = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("+ Add account")
        }

        if (state.accounts.isEmpty()) {
            Text("No accounts yet")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.accounts) { account ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { onAccountClick(account.id) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(text = account.name)
                                Text(text = account.type.name)
                                Text(
                                    text = state.banks.firstOrNull { it.id == account.bankProfileId }?.displayBankName() ?: "—",
                                )
                            }
                            IconButton(onClick = { editingAccount = account }) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit ${account.name}")
                            }
                        }
                    }
                }
            }
        }
    }

    editingAccount?.let { account ->
        EditAccountDialog(
            account = account,
            onDismiss = { editingAccount = null },
            onSave = { newName, newType, newNumber ->
                viewModel.editAccount(account.id, newName, newType, newNumber)
                editingAccount = null
            },
        )
    }

    if (showAddAccountDialog) {
        AddAccountDialog(
            banks = state.banks,
            onDismiss = { showAddAccountDialog = false },
            onAdd = { newName, newType, bankProfileId, newNumber ->
                viewModel.addAccount(
                    name = newName,
                    type = newType,
                    bankProfileId = bankProfileId,
                    accountNumber = newNumber,
                )
                showAddAccountDialog = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddAccountDialog(
    banks: List<BankProfile>,
    onDismiss: () -> Unit,
    onAdd: (String, AccountType, Long, String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.CHECKING) }
    var typeExpanded by remember { mutableStateOf(false) }
    var selectedBank by remember { mutableStateOf<BankProfile?>(null) }
    var bankExpanded by remember { mutableStateOf(false) }
    var accountNumber by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    modifier = Modifier.fillMaxWidth(),
                )

                ExposedDropdownMenuBox(
                    expanded = typeExpanded,
                    onExpandedChange = { typeExpanded = it },
                ) {
                    OutlinedTextField(
                        value = type.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = typeExpanded,
                        onDismissRequest = { typeExpanded = false },
                    ) {
                        AccountType.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.name) },
                                onClick = {
                                    type = option
                                    typeExpanded = false
                                },
                            )
                        }
                    }
                }

                if (banks.isEmpty()) {
                    Text("No banks available")
                } else {
                    val distinctBanks = remember(banks) { banks.distinctBy { it.displayBankName() } }
                    ExposedDropdownMenuBox(
                        expanded = bankExpanded,
                        onExpandedChange = { bankExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedBank?.displayBankName() ?: "Select bank",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Bank") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = bankExpanded,
                            onDismissRequest = { bankExpanded = false },
                        ) {
                            distinctBanks.forEach { bank ->
                                DropdownMenuItem(
                                    text = { Text(bank.displayBankName()) },
                                    onClick = {
                                        selectedBank = bank
                                        bankExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = it },
                    label = { Text("Account number (for import auto-detection)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bank = selectedBank
                    if (name.isNotBlank() && bank != null) {
                        onAdd(name, type, bank.id, accountNumber.takeIf { it.isNotBlank() })
                    }
                },
                enabled = name.isNotBlank() && selectedBank != null,
            ) {
                Text("Add account")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditAccountDialog(
    account: Account,
    onDismiss: () -> Unit,
    onSave: (String, AccountType, String?) -> Unit,
) {
    var name by remember(account.id) { mutableStateOf(account.name) }
    var type by remember(account.id) { mutableStateOf(account.type) }
    var typeExpanded by remember { mutableStateOf(false) }
    var accountNumber by remember(account.id) { mutableStateOf(account.accountNumber.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                ExposedDropdownMenuBox(
                    expanded = typeExpanded,
                    onExpandedChange = { typeExpanded = it },
                ) {
                    OutlinedTextField(
                        value = type.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Type") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                    )
                    ExposedDropdownMenu(
                        expanded = typeExpanded,
                        onDismissRequest = { typeExpanded = false },
                    ) {
                        AccountType.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.name) },
                                onClick = {
                                    type = option
                                    typeExpanded = false
                                },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = accountNumber,
                    onValueChange = { accountNumber = it },
                    label = { Text("Account number") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, type, accountNumber.takeIf { it.isNotBlank() }) },
                enabled = name.isNotBlank(),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
