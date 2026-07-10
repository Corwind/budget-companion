package eu.budgetcompanion.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.budgetcompanion.app.domain.filter.SharedFilter
import eu.budgetcompanion.app.domain.filter.Timeframe
import eu.budgetcompanion.app.domain.model.Account
import java.time.LocalDate

/** Renders the current filter as a short label and opens [FilterDialog] to change it. */
@Composable
fun FilterButton(
    filter: SharedFilter,
    accounts: List<Account>,
    onApply: (SharedFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDialog by remember { mutableStateOf(false) }

    OutlinedButton(onClick = { showDialog = true }, modifier = modifier) {
        Text(filterLabel(filter, accounts))
    }

    if (showDialog) {
        FilterDialog(
            filter = filter,
            accounts = accounts,
            onDismiss = { showDialog = false },
            onApply = {
                onApply(it)
                showDialog = false
            },
        )
    }
}

private fun filterLabel(filter: SharedFilter, accounts: List<Account>): String {
    val accountIds = filter.accountIds
    val accountsLabel = when {
        accountIds == null -> "All accounts"
        accountIds.isEmpty() -> "No accounts"
        accountIds.size == 1 -> accounts.firstOrNull { it.id in accountIds }?.name ?: "1 account"
        else -> "${accountIds.size} accounts"
    }
    val timeframeLabel = when (val tf = filter.timeframe) {
        Timeframe.AllTime -> "All time"
        Timeframe.ThisMonth -> "This month"
        Timeframe.ThisYear -> "This year"
        is Timeframe.Custom -> "${tf.start} – ${tf.end}"
    }
    return "$accountsLabel · $timeframeLabel"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterDialog(
    filter: SharedFilter,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onApply: (SharedFilter) -> Unit,
) {
    var selectedIds by remember { mutableStateOf(filter.accountIds) }
    var timeframeChoice by remember { mutableStateOf(filter.timeframe) }
    var customStart by remember { mutableStateOf((filter.timeframe as? Timeframe.Custom)?.start?.toString() ?: "") }
    var customEnd by remember { mutableStateOf((filter.timeframe as? Timeframe.Custom)?.end?.toString() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filters") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Accounts")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = selectedIds == null,
                        onClick = { selectedIds = null },
                        label = { Text("All accounts") },
                    )
                    accounts.forEach { account ->
                        val ids = selectedIds
                        val isSelected = ids == null || account.id in ids
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedIds = when {
                                    ids == null -> setOf(account.id)
                                    account.id in ids -> ids - account.id
                                    else -> ids + account.id
                                }
                            },
                            label = { Text(account.name) },
                        )
                    }
                }

                Text("Timeframe", modifier = Modifier.padding(top = 8.dp))
                listOf(
                    Timeframe.AllTime to "All time",
                    Timeframe.ThisMonth to "This month",
                    Timeframe.ThisYear to "This year",
                ).forEach { (option, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        RadioButton(
                            selected = timeframeChoice == option,
                            onClick = { timeframeChoice = option },
                        )
                        Text(label)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    RadioButton(
                        selected = timeframeChoice is Timeframe.Custom,
                        onClick = {
                            timeframeChoice = runCatching {
                                Timeframe.Custom(LocalDate.parse(customStart), LocalDate.parse(customEnd))
                            }.getOrDefault(Timeframe.Custom(LocalDate.now(), LocalDate.now()))
                        },
                    )
                    Text("Custom range")
                }
                if (timeframeChoice is Timeframe.Custom) {
                    OutlinedTextField(
                        value = customStart,
                        onValueChange = {
                            customStart = it
                            runCatching { Timeframe.Custom(LocalDate.parse(it), LocalDate.parse(customEnd)) }
                                .onSuccess { tf -> timeframeChoice = tf }
                        },
                        label = { Text("Start (yyyy-MM-dd)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = customEnd,
                        onValueChange = {
                            customEnd = it
                            runCatching { Timeframe.Custom(LocalDate.parse(customStart), LocalDate.parse(it)) }
                                .onSuccess { tf -> timeframeChoice = tf }
                        },
                        label = { Text("End (yyyy-MM-dd)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(SharedFilter(accountIds = selectedIds, timeframe = timeframeChoice)) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
