package eu.budgetcompanion.app.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.model.NeedsWants
import eu.budgetcompanion.app.domain.model.TransferCandidate
import eu.budgetcompanion.app.ui.components.FilterButton
import eu.budgetcompanion.app.ui.format.formatCents
import eu.budgetcompanion.app.ui.viewmodel.TransactionWithCategory
import eu.budgetcompanion.app.ui.viewmodel.TransactionsViewModel
import eu.budgetcompanion.app.ui.viewmodel.resolveMerchantOrTransferInfo

private const val UNCATEGORIZED_OPTION = "Uncategorized"
private const val NOT_TAGGED_OPTION = "Not tagged"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(viewModel: TransactionsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var needsWantsMenuExpanded by remember { mutableStateOf(false) }
    var detailItem by remember { mutableStateOf<TransactionWithCategory?>(null) }
    var includeSimilar by remember { mutableStateOf(false) }

    Column(modifier = modifier.padding(16.dp)) {
        FilterButton(
            filter = state.filter,
            accounts = state.accounts,
            onApply = { viewModel.updateFilter(it) },
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(onClick = { viewModel.categorizeNow() }, enabled = state.categorizableAccountIds.isNotEmpty()) {
                Text("Categorize now")
            }
            Button(onClick = { viewModel.detectTransfersNow() }) {
                Text("Detect transfers")
            }
        }

        if (state.selectionMode) {
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${state.selectedIds.size} selected")
                        TextButton(onClick = { viewModel.clearSelection() }) {
                            Text("Cancel")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
                                        viewModel.applyCategoryToSelected(null, includeSimilar)
                                        categoryMenuExpanded = false
                                    },
                                )
                                state.categories.forEach { category ->
                                    DropdownMenuItem(
                                        text = { Text(category.name) },
                                        onClick = {
                                            viewModel.applyCategoryToSelected(category.id, includeSimilar)
                                            categoryMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                        ExposedDropdownMenuBox(
                            expanded = needsWantsMenuExpanded,
                            onExpandedChange = { needsWantsMenuExpanded = it },
                        ) {
                            OutlinedTextField(
                                value = "Tag as…",
                                onValueChange = {},
                                readOnly = true,
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable),
                            )
                            ExposedDropdownMenu(
                                expanded = needsWantsMenuExpanded,
                                onDismissRequest = { needsWantsMenuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(NOT_TAGGED_OPTION) },
                                    onClick = {
                                        viewModel.applyNeedsWantsToSelected(null)
                                        needsWantsMenuExpanded = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Needs") },
                                    onClick = {
                                        viewModel.applyNeedsWantsToSelected(NeedsWants.NEEDS)
                                        needsWantsMenuExpanded = false
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Wants") },
                                    onClick = {
                                        viewModel.applyNeedsWantsToSelected(NeedsWants.WANTS)
                                        needsWantsMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = includeSimilar, onCheckedChange = { includeSimilar = it })
                        Text(
                            "Also apply to similar transactions (same amount, merchant/account)",
                            style = MaterialTheme.typography.bodySmall,
                        )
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
                        onClick = { detailItem = item },
                    )
                }
            }
        }
    }

    detailItem?.let { item ->
        TransactionDetailDialog(
            item = item,
            viewModel = viewModel,
            onDismiss = { detailItem = null },
        )
    }

    if (state.ambiguousTransfers.isNotEmpty()) {
        AmbiguousTransfersDialog(
            candidates = state.ambiguousTransfers,
            onConfirm = { viewModel.confirmTransfer(it) },
            onDismiss = { viewModel.dismissAmbiguousTransfers() },
        )
    }
}

@Composable
private fun AmbiguousTransfersDialog(
    candidates: List<TransferCandidate>,
    onConfirm: (TransferCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Possible transfers found") },
        text = {
            Column {
                candidates.forEach { candidate ->
                    Card(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(candidate.outgoing.rawDescription, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${formatCents(candidate.outgoing.amountCents)} · ${candidate.outgoing.date}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(candidate.incoming.rawDescription, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${formatCents(candidate.incoming.amountCents)} · ${candidate.incoming.date}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            Button(
                                onClick = { onConfirm(candidate) },
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            ) {
                                Text("Confirm")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun TransactionDetailDialog(
    item: TransactionWithCategory,
    viewModel: TransactionsViewModel,
    onDismiss: () -> Unit,
) {
    val transaction = item.transaction
    var transferAccountName by remember(transaction.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(transaction.id) {
        transferAccountName = viewModel.resolveTransferAccountName(transaction)
    }

    val merchantOrTransferInfo = resolveMerchantOrTransferInfo(transaction, transferAccountName)
    val categoryColor = remember(item.categoryColor) { Color(AndroidColor.parseColor(item.categoryColor)) }
    val needsWantsLabel = when (transaction.needsWantsTag) {
        NeedsWants.NEEDS -> "Needs"
        NeedsWants.WANTS -> "Wants"
        null -> "Not tagged"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transaction details") },
        text = {
            Column {
                DetailRow(label = "Reference", value = transaction.rawDescription)
                DetailRow(label = "Amount", value = formatCents(transaction.amountCents))
                DetailRow(label = merchantOrTransferInfo.label, value = merchantOrTransferInfo.value)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(categoryColor),
                    )
                    Text(text = "  ${item.categoryName}", style = MaterialTheme.typography.bodyMedium)
                }
                DetailRow(label = "Needs / Wants", value = needsWantsLabel)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(text = label, style = MaterialTheme.typography.labelSmall)
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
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
    onClick: () -> Unit,
) {
    val transaction = item.transaction
    val categoryColor = remember(item.categoryColor) { Color(AndroidColor.parseColor(item.categoryColor)) }
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (selectionMode) onSelect() else onClick() },
            onLongClick = onLongPress,
        ),
        colors = CardDefaults.cardColors(containerColor = categoryColor.copy(alpha = 0.15f)),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onSelect() })
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = transaction.normalizedMerchant ?: transaction.rawDescription,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "${item.categoryName} · ${transaction.date}", style = MaterialTheme.typography.bodySmall)
                        when (transaction.needsWantsTag) {
                            NeedsWants.NEEDS -> Text(
                                text = " · Needs",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                            NeedsWants.WANTS -> Text(
                                text = " · Wants",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            null -> {}
                        }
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
}
