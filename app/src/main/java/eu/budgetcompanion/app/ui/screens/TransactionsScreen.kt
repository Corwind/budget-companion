package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.ui.format.formatCents
import eu.budgetcompanion.app.ui.viewmodel.TransactionWithCategory
import eu.budgetcompanion.app.ui.viewmodel.TransactionsViewModel

private const val ALL_ACCOUNTS_OPTION = "All accounts"
private const val UNCATEGORIZED_OPTION = "Uncategorized"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(viewModel: TransactionsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.padding(16.dp)) {
        val selectedAccountName = state.accounts.firstOrNull { it.id == state.accountId }?.name
            ?: ALL_ACCOUNTS_OPTION

        ExposedDropdownMenuBox(
            expanded = accountMenuExpanded,
            onExpandedChange = { accountMenuExpanded = it },
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = selectedAccountName,
                onValueChange = {},
                readOnly = true,
                label = { Text("Account") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = accountMenuExpanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
            )
            ExposedDropdownMenu(
                expanded = accountMenuExpanded,
                onDismissRequest = { accountMenuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(ALL_ACCOUNTS_OPTION) },
                    onClick = {
                        viewModel.setAccount(null)
                        accountMenuExpanded = false
                    },
                )
                state.accounts.forEach { account ->
                    DropdownMenuItem(
                        text = { Text(account.name) },
                        onClick = {
                            viewModel.setAccount(account.id)
                            accountMenuExpanded = false
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { viewModel.categorizeNow() }, enabled = state.accountId != null) {
                Text("Categorize now")
            }
            Button(onClick = { viewModel.detectTransfersNow() }) {
                Text("Detect transfers")
            }
        }

        if (state.selectionMode) {
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${state.selectedIds.size} selected")

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExposedDropdownMenuBox(
                            expanded = categoryMenuExpanded,
                            onExpandedChange = { categoryMenuExpanded = it },
                        ) {
                            OutlinedTextField(
                                value = "Categorize as…",
                                onValueChange = {},
                                readOnly = true,
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = categoryMenuExpanded,
                                onDismissRequest = { categoryMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(UNCATEGORIZED_OPTION) },
                                    onClick = {
                                        viewModel.applyCategoryToSelected(null)
                                        categoryMenuExpanded = false
                                    },
                                )
                                state.categories.forEach { category ->
                                    DropdownMenuItem(
                                        text = { Text(category.name) },
                                        onClick = {
                                            viewModel.applyCategoryToSelected(category.id)
                                            categoryMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        TextButton(onClick = { viewModel.clearSelection() }) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }

        if (state.transactions.isEmpty()) {
            Text("No transactions yet")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.transactions) { item ->
                    TransactionRow(
                        item = item,
                        selectionMode = state.selectionMode,
                        isSelected = item.transaction.id in state.selectedIds,
                        onSelect = { viewModel.toggleSelected(item.transaction.id) },
                        onLongPress = { viewModel.enterSelectionMode(item.transaction.id) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionRow(
    item: TransactionWithCategory,
    selectionMode: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onLongPress: () -> Unit,
) {
    val transaction = item.transaction
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (selectionMode) onSelect() },
            onLongClick = onLongPress,
        ),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onSelect() })
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = transaction.normalizedMerchant ?: transaction.rawDescription,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = formatCents(transaction.amountCents),
                        color = if (transaction.amountCents < 0) MaterialTheme.colorScheme.error else Color(0xFF2E7D32),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = transaction.date.toString(), style = MaterialTheme.typography.bodySmall)
                    Text(text = item.categoryName, style = MaterialTheme.typography.bodySmall)
                }
                if (transaction.isTransfer) {
                    Text(
                        text = "Transfer",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
