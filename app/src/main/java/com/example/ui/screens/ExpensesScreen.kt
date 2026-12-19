package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.PicnicPlan
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyMeadowState
import com.example.ui.components.SearchInputBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.adaptiveAmberColor
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveEmeraldColor
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.util.ReportExporter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExpensesScreen(
    data: WorkspaceDataState,
    onSaveExpense: (Expense) -> Unit,
    onDeleteExpense: (Expense) -> Unit
) {
    val currency = data.settings?.currencySymbol ?: "$"
    var search by remember { mutableStateOf("") }
    var categoryFilter by remember { mutableStateOf<ExpenseCategory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var deletingExpense by remember { mutableStateOf<Expense?>(null) }

    val filtered = remember(data.expenses, search, categoryFilter) {
        data.expenses.filter { e ->
            (search.isBlank() ||
                e.title.contains(search, ignoreCase = true) ||
                e.paidTo.contains(search, ignoreCase = true) ||
                e.picnicPlanName.contains(search, ignoreCase = true)) &&
                (categoryFilter == null || e.categoryEnum == categoryFilter)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Collection", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            ReportExporter.formatMoney(currency, data.dashboard.totalCollected),
                            style = MaterialTheme.typography.titleSmall,
                            color = adaptiveEmeraldColor(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            ReportExporter.formatMoney(currency, data.dashboard.totalExpenses),
                            style = MaterialTheme.typography.titleSmall,
                            color = adaptiveAmberColor(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Remaining Fund", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            ReportExporter.formatMoney(currency, data.dashboard.remainingBalance),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (data.dashboard.remainingBalance >= 0) MaterialTheme.colorScheme.primary else adaptiveCrimsonColor(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = { showAddDialog = true },
                enabled = data.plans.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_expense_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (data.plans.isEmpty()) "Create a Picnic Plan First" else "Add Expense", fontWeight = FontWeight.SemiBold)
            }
        }

        item {
            SearchInputBar(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search expenses, payee, or picnic...",
                testTag = "expense_search_input"
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = categoryFilter == null,
                        onClick = { categoryFilter = null },
                        label = { Text("All (${data.expenses.size})") }
                    )
                }
                items(ExpenseCategory.entries) { cat ->
                    FilterChip(
                        selected = categoryFilter == cat,
                        onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                        label = { Text(cat.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyMeadowState(
                    title = "No Expenses Recorded",
                    subtitle = if (data.plans.isEmpty()) {
                        "Create a picnic plan before logging transportation, food, or ticket expenses."
                    } else {
                        "Track transport, groceries, accommodation, and ticket expenses linked to each picnic."
                    },
                    actionLabel = if (data.plans.isNotEmpty()) "Add Expense" else null,
                    onAction = if (data.plans.isNotEmpty()) ({ showAddDialog = true }) else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { exp ->
                ExpenseCard(
                    expense = exp,
                    currency = currency,
                    onEdit = { editingExpense = exp },
                    onDelete = { deletingExpense = exp }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showAddDialog && data.plans.isNotEmpty()) {
        AddEditExpenseDialog(
            existing = null,
            plans = data.plans,
            onDismiss = { showAddDialog = false },
            onSave = { exp ->
                onSaveExpense(exp)
                showAddDialog = false
            }
        )
    }

    editingExpense?.let { target ->
        AddEditExpenseDialog(
            existing = target,
            plans = data.plans,
            onDismiss = { editingExpense = null },
            onSave = { updated ->
                onSaveExpense(updated)
                editingExpense = null
            }
        )
    }

    deletingExpense?.let { target ->
        ConfirmActionDialog(
            title = "Delete Expense?",
            message = "Delete '${target.title}' (${ReportExporter.formatMoney(currency, target.amount)}) from ${target.picnicPlanName}? Remaining fund will be recalculated.",
            confirmLabel = "Delete",
            onConfirm = {
                onDeleteExpense(target)
                deletingExpense = null
            },
            onDismiss = { deletingExpense = null }
        )
    }
}

@Composable
private fun ExpenseCard(
    expense: Expense,
    currency: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expense_card_${expense.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(expense.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${expense.picnicPlanName} • ${expense.expenseDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "-${ReportExporter.formatMoney(currency, expense.amount)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = adaptiveAmberColor(),
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(expense.categoryEnum.label, HarvestAmberContainer, HarvestAmber)
                    Text(
                        "Paid to: ${expense.paidTo.ifBlank { "N/A" }} • By ${expense.addedByUsername}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit expense", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete expense", tint = adaptiveCrimsonColor())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEditExpenseDialog(
    existing: Expense?,
    plans: List<PicnicPlan>,
    onDismiss: () -> Unit,
    onSave: (Expense) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var category by remember { mutableStateOf(existing?.categoryEnum ?: ExpenseCategory.FOOD_AND_GROCERIES) }
    var amountText by remember { mutableStateOf(existing?.amount?.toString() ?: "") }
    var dateText by remember { mutableStateOf(existing?.expenseDate ?: today) }
    var paidTo by remember { mutableStateOf(existing?.paidTo ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var selectedPlan by remember {
        mutableStateOf(
            if (existing != null) plans.firstOrNull { it.id == existing.picnicPlanId } ?: plans.firstOrNull()
            else plans.firstOrNull()
        )
    }
    var catExpanded by remember { mutableStateOf(false) }
    var planExpanded by remember { mutableStateOf(false) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val isValid = title.trim().length >= 2 && parsedAmount > 0.0 && selectedPlan != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Expense" else "Edit Expense") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Expense Title *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
                )
                ExposedDropdownMenuBox(
                    expanded = planExpanded,
                    onExpandedChange = { planExpanded = it }
                ) {
                    OutlinedTextField(
                        value = selectedPlan?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Associated Picnic Plan *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = planExpanded,
                        onDismissRequest = { planExpanded = false }
                    ) {
                        plans.forEach { pl ->
                            DropdownMenuItem(
                                text = { Text(pl.name) },
                                onClick = {
                                    selectedPlan = pl
                                    planExpanded = false
                                }
                            )
                        }
                    }
                }
                ExposedDropdownMenuBox(
                    expanded = catExpanded,
                    onExpandedChange = { catExpanded = it }
                ) {
                    OutlinedTextField(
                        value = category.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category *") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = catExpanded,
                        onDismissRequest = { catExpanded = false }
                    ) {
                        ExpenseCategory.entries.forEach { cat ->
                            DropdownMenuItem(
                                text = { Text(cat.label) },
                                onClick = {
                                    category = cat
                                    catExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = paidTo,
                    onValueChange = { paidTo = it },
                    label = { Text("Paid To (Vendor / Person)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pl = selectedPlan ?: return@Button
                    val base = existing ?: Expense()
                    onSave(
                        base.copy(
                            title = title,
                            category = category.name,
                            amount = parsedAmount,
                            expenseDate = dateText,
                            paidTo = paidTo,
                            description = description,
                            picnicPlanId = pl.id,
                            picnicPlanName = pl.name
                        )
                    )
                },
                enabled = isValid,
                modifier = Modifier.testTag("save_expense_button")
            ) {
                Text(if (existing == null) "Add Expense" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
