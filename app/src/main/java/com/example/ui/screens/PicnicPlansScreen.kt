package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SportsHandball
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.example.data.model.PlanFinancialSummary
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyMeadowState
import com.example.ui.components.PaymentStatusBadge
import com.example.ui.components.PicnicStatusBadge
import com.example.ui.components.SearchInputBar
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveEmeraldColor
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.util.ReportExporter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PicnicPlansScreen(
    data: WorkspaceDataState,
    onSavePlan: (PicnicPlan) -> Unit,
    onUpdateStatus: (PicnicPlan, PicnicStatus) -> Unit,
    onDeleteOrArchivePlan: (PicnicPlan) -> Unit,
    onNavigateToPlan: (PicnicPlan) -> Unit = {}
) {
    val currency = data.settings?.currencySymbol ?: "$"
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<PicnicStatus?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<PicnicPlan?>(null) }
    var viewingSummary by remember { mutableStateOf<PlanFinancialSummary?>(null) }
    var deletingPlan by remember { mutableStateOf<PicnicPlan?>(null) }

    val filtered = remember(data.planSummaries, search, statusFilter) {
        data.planSummaries.filter { s ->
            val matchesSearch = search.isBlank() ||
                s.plan.name.contains(search, ignoreCase = true) ||
                s.plan.destination.contains(search, ignoreCase = true)
            val matchesStatus = statusFilter == null || s.plan.statusEnum == statusFilter
            matchesSearch && matchesStatus
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = { showCreateDialog = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("add_picnic_plan_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Create Picnic Plan", fontWeight = FontWeight.SemiBold)
            }
        }

        item {
            SearchInputBar(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search picnic plans or destinations...",
                testTag = "plan_search_input"
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${data.planSummaries.size})") }
                    )
                }
                items(PicnicStatus.entries) { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(st.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyMeadowState(
                    title = "No Picnic Plans Yet",
                    subtitle = "Create a picnic plan with destination, budget, food menu, and per-person contribution.",
                    actionLabel = "Create First Plan",
                    onAction = { showCreateDialog = true }
                )
            }
        } else {
            items(filtered, key = { it.plan.id }) { summary ->
                PicnicPlanCard(
                    summary = summary,
                    currency = currency,
                    onClick = { viewingSummary = summary },
                    onEdit = { editingPlan = summary.plan },
                    onDelete = { deletingPlan = summary.plan },
                    onNavigate = { onNavigateToPlan(summary.plan) }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCreateDialog) {
        AddEditPicnicPlanDialog(
            existing = null,
            onDismiss = { showCreateDialog = false },
            onSave = { plan ->
                onSavePlan(plan)
                showCreateDialog = false
            }
        )
    }

    editingPlan?.let { target ->
        AddEditPicnicPlanDialog(
            existing = target,
            onDismiss = { editingPlan = null },
            onSave = { updated ->
                onSavePlan(updated)
                editingPlan = null
            }
        )
    }

    viewingSummary?.let { selected ->
        val latest = data.planSummaries.firstOrNull { it.plan.id == selected.plan.id } ?: selected
        PicnicPlanDetailDialog(
            summary = latest,
            currency = currency,
            onUpdateStatus = { newStatus -> onUpdateStatus(latest.plan, newStatus) },
            onDismiss = { viewingSummary = null }
        )
    }

    deletingPlan?.let { target ->
        val hasFinancials = data.payments.any { it.picnicPlanId == target.id } ||
            data.expenses.any { it.picnicPlanId == target.id }
        ConfirmActionDialog(
            title = if (hasFinancials) "Archive Picnic Plan?" else "Delete Picnic Plan?",
            message = if (hasFinancials) {
                "'${target.name}' has financial payments or expenses. Archiving it hides it from active plans while preserving all historical financial records."
            } else {
                "Permanently delete '${target.name}'? This plan has no recorded payments or expenses."
            },
            confirmLabel = if (hasFinancials) "Archive Plan" else "Delete Plan",
            onConfirm = {
                onDeleteOrArchivePlan(target)
                deletingPlan = null
            },
            onDismiss = { deletingPlan = null }
        )
    }
}

@Composable
private fun PicnicPlanCard(
    summary: PlanFinancialSummary,
    currency: String,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onNavigate: () -> Unit
) {
    val p = summary.plan
    val budgetRatio = if (p.estimatedBudget > 0.0) {
        (summary.totalCollected / p.estimatedBudget).toFloat().coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("plan_card_${p.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "${p.picnicDate} • ${p.destination}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PicnicStatusBadge(p.statusEnum)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Collected: ${ReportExporter.formatMoney(currency, summary.totalCollected)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveEmeraldColor(),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Expenses: ${ReportExporter.formatMoney(currency, summary.totalExpenses)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveCrimsonColor(),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            LinearProgressIndicator(
                progress = { budgetRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "${summary.registrations.size} participant(s) • Fee: ${ReportExporter.formatMoney(currency, p.perPersonContribution)}/person",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "Net Fund: ${ReportExporter.formatMoney(currency, summary.remainingFund)} • Budget: ${ReportExporter.formatMoney(currency, p.estimatedBudget)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row {
                    IconButton(
                        onClick = onNavigate,
                        modifier = Modifier.testTag("navigate_plan_btn_${p.id}")
                    ) {
                        Icon(Icons.Rounded.Navigation, contentDescription = "Navigate to destination", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit plan", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete plan", tint = adaptiveCrimsonColor())
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEditPicnicPlanDialog(
    existing: PicnicPlan?,
    onDismiss: () -> Unit,
    onSave: (PicnicPlan) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var destination by remember { mutableStateOf(existing?.destination ?: "") }
    var picnicDate by remember { mutableStateOf(existing?.picnicDate ?: today) }
    var startTime by remember { mutableStateOf(existing?.startTime ?: "08:00 AM") }
    var returnTime by remember { mutableStateOf(existing?.returnTime ?: "06:00 PM") }
    var startingLocation by remember { mutableStateOf(existing?.startingLocation ?: "") }
    var transport by remember { mutableStateOf(existing?.transportationDetails ?: "") }
    var budgetText by remember { mutableStateOf(existing?.estimatedBudget?.toString() ?: "5000") }
    var contributionText by remember { mutableStateOf(existing?.perPersonContribution?.toString() ?: "500") }
    var foodMenu by remember { mutableStateOf(existing?.foodMenu ?: "") }
    var activities by remember { mutableStateOf(existing?.activities ?: "") }
    var instructions by remember { mutableStateOf(existing?.specialInstructions ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var status by remember { mutableStateOf(existing?.statusEnum ?: PicnicStatus.UPCOMING) }
    var statusExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Create Picnic Plan" else "Edit Picnic Plan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Picnic Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("plan_name_input")
                )
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    label = { Text("Destination *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("plan_destination_input")
                )
                OutlinedTextField(
                    value = picnicDate,
                    onValueChange = { picnicDate = it },
                    label = { Text("Picnic Date (YYYY-MM-DD) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text("Start Time") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = returnTime,
                        onValueChange = { returnTime = it },
                        label = { Text("Return Time") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = startingLocation,
                    onValueChange = { startingLocation = it },
                    label = { Text("Starting Location") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = transport,
                    onValueChange = { transport = it },
                    label = { Text("Transportation Details") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { budgetText = it },
                        label = { Text("Est. Budget") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = contributionText,
                        onValueChange = { contributionText = it },
                        label = { Text("Per Person (Def 500)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = "Default payment is 500 • Minimum payment is 300 • Any amount ≥ 300 allowed",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExposedDropdownMenuBox(
                    expanded = statusExpanded,
                    onExpandedChange = { statusExpanded = it }
                ) {
                    OutlinedTextField(
                        value = status.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Plan Status") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = statusExpanded,
                        onDismissRequest = { statusExpanded = false }
                    ) {
                        PicnicStatus.entries.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(st.label) },
                                onClick = {
                                    status = st
                                    statusExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = foodMenu,
                    onValueChange = { foodMenu = it },
                    label = { Text("Food Menu") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = activities,
                    onValueChange = { activities = it },
                    label = { Text("Activities") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Special Instructions") },
                    maxLines = 3,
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
                    val base = existing ?: PicnicPlan()
                    onSave(
                        base.copy(
                            name = name,
                            destination = destination,
                            picnicDate = picnicDate,
                            startTime = startTime,
                            returnTime = returnTime,
                            startingLocation = startingLocation,
                            transportationDetails = transport,
                            estimatedBudget = budgetText.toDoubleOrNull() ?: 0.0,
                            perPersonContribution = contributionText.toDoubleOrNull() ?: 0.0,
                            foodMenu = foodMenu,
                            activities = activities,
                            specialInstructions = instructions,
                            description = description,
                            status = status.name
                        )
                    )
                },
                enabled = name.trim().length >= 2 && destination.trim().length >= 2,
                modifier = Modifier.testTag("save_plan_button")
            ) {
                Text(if (existing == null) "Create Plan" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PicnicPlanDetailDialog(
    summary: PlanFinancialSummary,
    currency: String,
    onUpdateStatus: (PicnicStatus) -> Unit,
    onDismiss: () -> Unit
) {
    val p = summary.plan
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(p.name)
                PicnicStatusBadge(p.statusEnum)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailLine(Icons.Rounded.LocationOn, "Destination", p.destination)
                DetailLine(Icons.Rounded.CalendarToday, "Schedule", "${p.picnicDate} (${p.startTime} – ${p.returnTime})")
                if (p.startingLocation.isNotBlank()) DetailLine(Icons.Rounded.LocationOn, "Meetup", p.startingLocation)
                if (p.transportationDetails.isNotBlank()) DetailLine(Icons.Rounded.DirectionsBus, "Transport", p.transportationDetails)
                if (p.foodMenu.isNotBlank()) DetailLine(Icons.Rounded.Restaurant, "Food Menu", p.foodMenu)
                if (p.activities.isNotBlank()) DetailLine(Icons.Rounded.SportsHandball, "Activities", p.activities)
                if (p.specialInstructions.isNotBlank()) Text("Instructions: ${p.specialInstructions}", style = MaterialTheme.typography.bodySmall)
                if (p.description.isNotBlank()) Text(p.description, style = MaterialTheme.typography.bodySmall)

                HorizontalDivider()
                Text("Update Status", style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PicnicStatus.entries) { st ->
                        FilterChip(
                            selected = p.statusEnum == st,
                            onClick = { onUpdateStatus(st) },
                            label = { Text(st.label) },
                            modifier = Modifier.testTag("detail_status_${st.name}")
                        )
                    }
                }

                HorizontalDivider()
                Text("Financial Summary", style = MaterialTheme.typography.titleSmall)
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Estimated Budget: ${ReportExporter.formatMoney(currency, p.estimatedBudget)}", style = MaterialTheme.typography.bodySmall)
                        Text("Total Payable: ${ReportExporter.formatMoney(currency, summary.totalPayable)}", style = MaterialTheme.typography.bodySmall)
                        Text("Total Collected: ${ReportExporter.formatMoney(currency, summary.totalCollected)}", style = MaterialTheme.typography.bodySmall, color = adaptiveEmeraldColor(), fontWeight = FontWeight.SemiBold)
                        Text("Total Pending: ${ReportExporter.formatMoney(currency, summary.totalPending)}", style = MaterialTheme.typography.bodySmall, color = adaptiveCrimsonColor())
                        Text("Total Expenses: ${ReportExporter.formatMoney(currency, summary.totalExpenses)}", style = MaterialTheme.typography.bodySmall)
                        Text("Net Remaining Fund: ${ReportExporter.formatMoney(currency, summary.remainingFund)}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }

                HorizontalDivider()
                Text("Enrolled Participants (${summary.registrations.size})", style = MaterialTheme.typography.titleSmall)
                if (summary.registrations.isEmpty()) {
                    Text("No participants enrolled yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    summary.registrations.forEach { reg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(reg.participantName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Paid ${ReportExporter.formatMoney(currency, reg.amountPaid)} / ${ReportExporter.formatMoney(currency, reg.amountPayable)}",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            PaymentStatusBadge(reg.paymentStatusEnum)
                        }
                    }
                }

                HorizontalDivider()
                Text("Plan Expenses (${summary.expenses.size})", style = MaterialTheme.typography.titleSmall)
                if (summary.expenses.isEmpty()) {
                    Text("No expenses recorded for this plan.", style = MaterialTheme.typography.bodySmall)
                } else {
                    summary.expenses.forEach { exp ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${exp.title} (${exp.categoryEnum.label})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(ReportExporter.formatMoney(currency, exp.amount), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun DetailLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall)
        }
    }
}
