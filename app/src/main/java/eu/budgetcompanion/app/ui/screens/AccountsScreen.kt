package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.model.AccountType
import eu.budgetcompanion.app.domain.model.BankProfile
import eu.budgetcompanion.app.ui.viewmodel.AccountsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(viewModel: AccountsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()

    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.CHECKING) }
    var typeExpanded by remember { mutableStateOf(false) }
    var selectedBank by remember { mutableStateOf<BankProfile?>(null) }
    var bankExpanded by remember { mutableStateOf(false) }
    var accountNumber by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

        if (state.banks.isEmpty()) {
            Text("No banks available")
        } else {
            ExposedDropdownMenuBox(
                expanded = bankExpanded,
                onExpandedChange = { bankExpanded = it },
            ) {
                OutlinedTextField(
                    value = selectedBank?.bankName ?: "Select bank",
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
                    state.banks.forEach { bank ->
                        DropdownMenuItem(
                            text = { Text(bank.bankName) },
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

        Button(
            onClick = {
                val bank = selectedBank
                if (name.isNotBlank() && bank != null) {
                    viewModel.addAccount(
                        name = name,
                        type = type,
                        bankProfileId = bank.id,
                        accountNumber = accountNumber.takeIf { it.isNotBlank() },
                    )
                    name = ""
                    accountNumber = ""
                }
            },
            enabled = name.isNotBlank() && selectedBank != null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Add account")
        }

        if (state.accounts.isEmpty()) {
            Text("No accounts yet")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.accounts) { account ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = account.name)
                            Text(text = account.type.name)
                            Text(text = state.banks.firstOrNull { it.id == account.bankProfileId }?.bankName ?: "—")
                        }
                    }
                }
            }
        }
    }
}
