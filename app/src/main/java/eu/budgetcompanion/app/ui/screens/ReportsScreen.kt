package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.budgetcompanion.app.domain.model.WidgetConfig
import eu.budgetcompanion.app.domain.model.WidgetType
import eu.budgetcompanion.app.domain.report.PeriodSummary
import eu.budgetcompanion.app.ui.chart.ExpandedBarChart
import eu.budgetcompanion.app.ui.chart.ExpandedPieChart
import eu.budgetcompanion.app.ui.components.FilterButton
import eu.budgetcompanion.app.ui.format.formatCents
import eu.budgetcompanion.app.ui.viewmodel.ReportsUiState
import eu.budgetcompanion.app.ui.viewmodel.ReportsViewModel
import eu.budgetcompanion.app.ui.widget.BarCategoryWidget
import eu.budgetcompanion.app.ui.widget.NeedsWantsChartWidget
import eu.budgetcompanion.app.ui.widget.PieCategoryWidget
import eu.budgetcompanion.app.ui.widget.TextAnnualWidget
import eu.budgetcompanion.app.ui.widget.TextCategoriesWidget
import eu.budgetcompanion.app.ui.widget.TextMonthlyWidget
import eu.budgetcompanion.app.ui.widget.TextNeedsWantsWidget
import eu.budgetcompanion.app.ui.widget.categoryBarEntries
import eu.budgetcompanion.app.ui.widget.categoryPieSlices
import eu.budgetcompanion.app.ui.widget.needsWantsPieSlices

private const val ITEM_HEIGHT_DP = 64

private val EXPANDABLE_WIDGET_TYPES = setOf(
    WidgetType.PIE_CATEGORY,
    WidgetType.BAR_CATEGORY,
    WidgetType.NEEDS_WANTS_CHART,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(viewModel: ReportsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var showAddWidgetDialog by remember { mutableStateOf(false) }
    var expandedWidget by remember { mutableStateOf<WidgetConfig?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = "Reports", style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = { viewModel.toggleEditMode() }) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit layout")
            }
        }

        FilterButton(
            filter = state.filter,
            accounts = state.accounts,
            onApply = { viewModel.updateFilter(it) },
            modifier = Modifier.fillMaxWidth(),
        )

        PeriodSummaryCard(state.periodSummary)

        WidgetList(
            state = state,
            editMode = state.editMode,
            onMove = { id, index -> viewModel.moveToPosition(id, index) },
            onRemove = { viewModel.removeWidget(it) },
            onExpand = { expandedWidget = it },
        )

        if (state.editMode) {
            TextButton(onClick = { showAddWidgetDialog = true }) {
                Text("+ Add widget")
            }
        }
    }

    if (showAddWidgetDialog) {
        AddWidgetDialog(
            onDismiss = { showAddWidgetDialog = false },
            onSelect = {
                viewModel.addWidget(it)
                showAddWidgetDialog = false
            },
        )
    }

    expandedWidget?.let { widget ->
        ExpandedWidgetDialog(widget = widget, state = state, onDismiss = { expandedWidget = null })
    }
}

@Composable
private fun ExpandedWidgetDialog(widget: WidgetConfig, state: ReportsUiState, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (widget.type) {
                    WidgetType.BAR_CATEGORY -> ExpandedBarChart(
                        entries = categoryBarEntries(state.categoryBreakdown),
                        modifier = Modifier.height(240.dp),
                    )
                    WidgetType.PIE_CATEGORY -> ExpandedPieChart(
                        slices = categoryPieSlices(state.categoryBreakdown),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    WidgetType.NEEDS_WANTS_CHART -> {
                        val breakdown = state.needsWantsBreakdown
                        if (breakdown != null) {
                            ExpandedPieChart(
                                slices = needsWantsPieSlices(breakdown),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    else -> Unit
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    }
}

@Composable
private fun WidgetList(
    state: ReportsUiState,
    editMode: Boolean,
    onMove: (id: Long, targetIndex: Int) -> Unit,
    onRemove: (Long) -> Unit,
    onExpand: (WidgetConfig) -> Unit,
) {
    val density = LocalDensity.current
    val itemHeightPx = with(density) { ITEM_HEIGHT_DP.dp.toPx() }
    var dragAccumPx by remember { mutableStateOf(0f) }
    val sortedWidgets = state.widgets.sortedBy { it.position }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        sortedWidgets.forEach { widget ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                if (editMode) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "Reorder ${widget.type.name}",
                        modifier = Modifier
                            .padding(top = 8.dp, end = 8.dp)
                            .pointerInput(widget.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragAccumPx = 0f },
                                    onDragEnd = { dragAccumPx = 0f },
                                    onDragCancel = { dragAccumPx = 0f },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragAccumPx += dragAmount.y
                                        val currentIndex = state.widgets.sortedBy { it.position }.indexOfFirst { it.id == widget.id }
                                        if (dragAccumPx > itemHeightPx) {
                                            onMove(widget.id, currentIndex + 1)
                                            dragAccumPx -= itemHeightPx
                                        } else if (dragAccumPx < -itemHeightPx) {
                                            onMove(widget.id, currentIndex - 1)
                                            dragAccumPx += itemHeightPx
                                        }
                                    },
                                )
                            },
                    )
                }
                val isExpandable = !editMode && widget.type in EXPANDABLE_WIDGET_TYPES
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .let { if (isExpandable) it.clickable { onExpand(widget) } else it },
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        WidgetContent(widget, state)
                    }
                }
                if (editMode) {
                    IconButton(onClick = { onRemove(widget.id) }) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove ${widget.type.name}")
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetContent(widget: WidgetConfig, state: ReportsUiState) {
    when (widget.type) {
        WidgetType.PIE_CATEGORY -> PieCategoryWidget(state.categoryBreakdown)
        WidgetType.BAR_CATEGORY -> BarCategoryWidget(state.categoryBreakdown)
        WidgetType.NEEDS_WANTS_CHART -> NeedsWantsChartWidget(state.needsWantsBreakdown)
        WidgetType.TEXT_NEEDS_WANTS -> TextNeedsWantsWidget(state.needsWantsBreakdown)
        WidgetType.TEXT_CATEGORIES -> TextCategoriesWidget(state.categoryBreakdown)
        WidgetType.TEXT_MONTHLY -> TextMonthlyWidget(state.monthlySummaries)
        WidgetType.TEXT_ANNUAL -> TextAnnualWidget(state.annualSummaries)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWidgetDialog(onDismiss: () -> Unit, onSelect: (WidgetType) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(WidgetType.entries.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add widget") },
        text = {
            ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                OutlinedTextField(
                    value = selected.name,
                    onValueChange = {},
                    readOnly = true,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                )
                ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    WidgetType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = { Text(type.name) },
                            onClick = {
                                selected = type
                                expanded = false
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(selected) }) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun PeriodSummaryCard(summary: PeriodSummary?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (summary == null) {
                Text(text = "No data yet.")
            } else {
                Text(text = "Income: ${formatCents(summary.incomeCents)}")
                Text(text = "Spending: ${formatCents(summary.spendingCents)}")
                HorizontalDivider()
                Text(text = "Net: ${formatCents(summary.netCents)}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
