package eu.budgetcompanion.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import eu.budgetcompanion.app.domain.model.Category
import eu.budgetcompanion.app.ui.viewmodel.CategorySettingsViewModel

private val SWATCHES = listOf(
    "#E57373", "#F06292", "#BA68C8", "#9575CD", "#7986CB", "#64B5F6",
    "#4FC3F7", "#4DD0E1", "#4DB6AC", "#81C784", "#AED581", "#DCE775",
    "#FFD54F", "#FFB74D", "#FF8A65", "#A1887F", "#90A4AE", "#9CCC65",
)

@Composable
fun CategorySettingsScreen(viewModel: CategorySettingsViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp)) {
        Text(text = "Categories", style = MaterialTheme.typography.headlineSmall)

        Button(onClick = { showAddDialog = true }, modifier = Modifier.padding(top = 12.dp)) {
            Text("Add category")
        }

        if (state.categories.isEmpty()) {
            Text("No categories yet", modifier = Modifier.padding(top = 16.dp))
        } else {
            LazyColumn(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.categories) { category ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(androidx.compose.foundation.shape.CircleShape)
                                        .background(Color(category.color.toColorInt())),
                                )
                                Text(text = category.name, modifier = Modifier.padding(start = 8.dp))
                            }
                            Row {
                                IconButton(onClick = { editingCategory = category }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit ${category.name}")
                                }
                                IconButton(onClick = { viewModel.deleteCategory(category.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete ${category.name}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CategoryEditDialog(
            initialName = "",
            initialColor = SWATCHES.first(),
            onDismiss = { showAddDialog = false },
            onSave = { name, color ->
                viewModel.addCategory(name, color)
                showAddDialog = false
            },
        )
    }

    editingCategory?.let { category ->
        CategoryEditDialog(
            initialName = category.name,
            initialColor = category.color,
            onDismiss = { editingCategory = null },
            onSave = { name, color ->
                viewModel.updateCategory(category.id, name, color)
                editingCategory = null
            },
        )
    }
}

@Composable
private fun CategoryEditDialog(
    initialName: String,
    initialColor: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Category") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(text = "Color", modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                LazyRow {
                    items(SWATCHES) { swatch ->
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .size(32.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color(swatch.toColorInt()))
                                .clickable { color = swatch }
                                .then(
                                    if (swatch == color) {
                                        Modifier.padding(2.dp)
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, color) }, enabled = name.isNotBlank()) {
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
