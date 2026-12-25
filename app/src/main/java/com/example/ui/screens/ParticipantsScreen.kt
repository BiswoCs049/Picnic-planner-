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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Participant
import com.example.data.model.ParticipantSummary
import com.example.data.model.Payment
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.remote.BulkParticipantEntry
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyMeadowState
import com.example.ui.components.PaymentStatusBadge
import com.example.ui.components.SearchInputBar
import com.example.ui.theme.BerryCrimson
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowActionGreen
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveEmeraldColor
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.util.ReportExporter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ParticipantsScreen(
    data: WorkspaceDataState,
    onAddParticipant: (String, String, String, String, String, PicnicPlan?, Double, com.example.data.model.AttendanceStatus, Double, com.example.data.model.PaymentMethod, String) -> Unit,
    onBulkAdd: (List<BulkParticipantEntry>, String, PicnicPlan?, Double) -> Unit,
    onUpdateParticipant: (Participant) -> Unit,
    onEnrollInPlan: (Participant, PicnicPlan, Double) -> Unit,
    onUpdateRegistrationPayable: (String, Double) -> Unit,
    onSettlePayment: (PicnicParticipant, Double) -> Unit = { _, _ -> },
    onDeleteParticipant: (Participant) -> Unit
) {
    val currency = data.settings?.currencySymbol ?: "$"
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<PaymentStatus?>(null) }
    var sortAscending by remember { mutableStateOf(true) }
    var pageSize by remember { mutableIntStateOf(15) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showBulkDialog by remember { mutableStateOf(false) }
    var editingParticipant by remember { mutableStateOf<Participant?>(null) }
    var viewingSummary by remember { mutableStateOf<ParticipantSummary?>(null) }
    var settlingSummary by remember { mutableStateOf<ParticipantSummary?>(null) }
    var deletingParticipant by remember { mutableStateOf<Participant?>(null) }

    val filtered = remember(data.participantSummaries, search, statusFilter, sortAscending) {
        data.participantSummaries
            .filter { item ->
                val matchesSearch = search.isBlank() ||
                    item.participant.fullName.contains(search, ignoreCase = true) ||
                    item.participant.phone.contains(search, ignoreCase = true)
                val matchesStatus = statusFilter == null || item.aggregateStatus == statusFilter
                matchesSearch && matchesStatus
            }
            .let { list ->
                if (sortAscending) list.sortedBy { it.participant.fullName.lowercase() }
                else list.sortedByDescending { it.participant.fullName.lowercase() }
            }
    }

    val visibleItems = remember(filtered, pageSize) { filtered.take(pageSize) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_participant_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Person", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = { showBulkDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bulk_add_participant_button")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bulk Add", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            SearchInputBar(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search participants by name or phone...",
                testTag = "participant_search_input"
            )
        }

        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${data.participantSummaries.size})") }
                    )
                }
                items(PaymentStatus.entries) { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(st.label) }
                    )
                }
                item {
                    FilterChip(
                        selected = !sortAscending,
                        onClick = { sortAscending = !sortAscending },
                        leadingIcon = { Icon(Icons.Rounded.SortByAlpha, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (sortAscending) "A–Z" else "Z–A") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyMeadowState(
                    title = "No Participants Found",
                    subtitle = if (data.participants.isEmpty()) {
                        "Add participants individually or in bulk to start tracking picnic contributions."
                    } else {
                        "Try adjusting your search or payment status filter."
                    },
                    actionLabel = if (data.participants.isEmpty()) "Add First Participant" else null,
                    onAction = if (data.participants.isEmpty()) ({ showAddDialog = true }) else null
                )
            }
        } else {
            items(visibleItems, key = { it.participant.id }) { summary ->
                ParticipantCard(
                    summary = summary,
                    currency = currency,
                    onClick = { viewingSummary = summary },
                    onConfirmPayment = { settlingSummary = summary },
                    onEdit = { editingParticipant = summary.participant },
                    onDelete = { deletingParticipant = summary.participant }
                )
            }

            if (filtered.size > visibleItems.size) {
                item {
                    OutlinedButton(
                        onClick = { pageSize += 15 },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("load_more_participants_button")
                    ) {
                        Text("Load More (${filtered.size - visibleItems.size} remaining)")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showAddDialog) {
        AddEditParticipantDialog(
            existing = null,
            plans = data.plans,
            existingNames = data.participants.map { it.fullName.trim().lowercase() },
            onDismiss = { showAddDialog = false },
            onSaveNew = { name, phone, addr, date, notes, plan, payable, attendance, paidAmt, method, ref ->
                onAddParticipant(name, phone, addr, date, notes, plan, payable, attendance, paidAmt, method, ref)
                showAddDialog = false
            },
            onSaveEdit = {}
        )
    }

    editingParticipant?.let { target ->
        AddEditParticipantDialog(
            existing = target,
            plans = data.plans,
            existingNames = data.participants.filter { it.id != target.id }.map { it.fullName.trim().lowercase() },
            onDismiss = { editingParticipant = null },
            onSaveNew = { _, _, _, _, _, _, _, _, _, _, _ -> },
            onSaveEdit = { updated ->
                onUpdateParticipant(updated)
                editingParticipant = null
            }
        )
    }

    if (showBulkDialog) {
        BulkAddParticipantsDialog(
            plans = data.plans,
            onDismiss = { showBulkDialog = false },
            onConfirm = { entries, regDate, plan, payable ->
                onBulkAdd(entries, regDate, plan, payable)
                showBulkDialog = false
            }
        )
    }

    viewingSummary?.let { current ->
        // Keep synced with latest snapshot
        val latest = data.participantSummaries.firstOrNull { it.participant.id == current.participant.id } ?: current
        val personPayments = data.payments.filter { it.participantId == latest.participant.id && !it.voided }
        ParticipantProfileDialog(
            summary = latest,
            payments = personPayments,
            allPlans = data.plans,
            currency = currency,
            onEnrollInPlan = { plan, payable -> onEnrollInPlan(latest.participant, plan, payable) },
            onUpdatePayable = onUpdateRegistrationPayable,
            onDismiss = { viewingSummary = null }
        )
    }

    settlingSummary?.let { target ->
        val latest = data.participantSummaries.firstOrNull { it.participant.id == target.participant.id } ?: target
        SettlePaymentSliderDialog(
            summary = latest,
            currency = currency,
            onDismiss = { settlingSummary = null },
            onConfirmSettle = { registration, settledAmount ->
                onSettlePayment(registration, settledAmount)
                settlingSummary = null
            }
        )
    }

    deletingParticipant?.let { target ->
        val hasPayments = data.payments.any { it.participantId == target.id }
        ConfirmActionDialog(
            title = if (hasPayments) "Archive Participant?" else "Delete Participant?",
            message = if (hasPayments) {
                "${target.fullName} has historical payment transactions. Removing them will archive their profile while preserving all payment records."
            } else {
                "Permanently delete ${target.fullName} and any zero-payment registrations?"
            },
            confirmLabel = if (hasPayments) "Archive" else "Delete",
            onConfirm = {
                onDeleteParticipant(target)
                deletingParticipant = null
            },
            onDismiss = { deletingParticipant = null }
        )
    }
}

@Composable
private fun ParticipantCard(
    summary: ParticipantSummary,
    currency: String,
    onClick: () -> Unit,
    onConfirmPayment: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val p = summary.participant
    val hasDueBalance = summary.registrations.any { it.active && it.remainingBalance > 0.009 }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("participant_card_${p.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(p.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        com.example.ui.components.AttendanceStatusBadge(p.attendanceStatusEnum)
                    }
                    Text(
                        text = buildString {
                            append("Reg: ${p.registrationDate}")
                            if (p.phone.isNotBlank()) append(" • ${p.phone}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PaymentStatusBadge(summary.aggregateStatus)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Paid ${ReportExporter.formatMoney(currency, summary.totalPaid)} / ${ReportExporter.formatMoney(currency, summary.totalPayable)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Balance: ${ReportExporter.formatMoney(currency, summary.remainingBalance)} • ${summary.registrations.size} plan(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (summary.remainingBalance > 0.0) adaptiveCrimsonColor() else adaptiveEmeraldColor()
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasDueBalance) {
                        Button(
                            onClick = onConfirmPayment,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MeadowActionGreen,
                                contentColor = androidx.compose.ui.graphics.Color.White
                            ),
                            modifier = Modifier.testTag("confirm_payment_button_${p.id}")
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Confirm Pay", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit participant", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete participant", tint = adaptiveCrimsonColor())
                    }
                }
            }
        }
    }
}

@Composable
private fun SettlePaymentSliderDialog(
    summary: ParticipantSummary,
    currency: String,
    onDismiss: () -> Unit,
    onConfirmSettle: (PicnicParticipant, Double) -> Unit
) {
    val unpaidRegistrations = remember(summary.registrations) {
        summary.registrations.filter { it.active && it.remainingBalance > 0.009 }
    }
    var selectedReg by remember(unpaidRegistrations) {
        mutableStateOf(unpaidRegistrations.firstOrNull())
    }
    val reg = selectedReg
    val maxDue = reg?.remainingBalance?.coerceAtLeast(0.0) ?: 0.0
    val minAmount = PicnicFinancialMath.MIN_PAYMENT_AMOUNT
    val minLabel = minAmount.toInt()
    val defaultAmount = PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT
    val defaultLabel = defaultAmount.toInt()
    val quickAmounts = remember { listOf(300, 500, 750, 1000, 1500) }

    var amountInputText by remember(reg?.id) {
        mutableStateOf(defaultLabel.toString())
    }
    val enteredAmount = amountInputText.toDoubleOrNull() ?: 0.0
    val settledAmount = PicnicFinancialMath.roundCents(enteredAmount)
    val isBelowMin = enteredAmount < minAmount
    val isExtraContribution = !isBelowMin && enteredAmount > maxDue + 0.009
    val extraAmount = (enteredAmount - maxDue).coerceAtLeast(0.0)
    val balanceAfter = PicnicFinancialMath.roundCents((maxDue - enteredAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Settle Payment • ${summary.participant.fullName}")
        },
        text = {
            if (reg == null || maxDue <= 0.009) {
                Text("No outstanding balance remaining to settle.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (unpaidRegistrations.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(unpaidRegistrations, key = { it.id }) { candidate ->
                                FilterChip(
                                    selected = candidate.id == reg.id,
                                    onClick = { selectedReg = candidate },
                                    label = { Text("${candidate.picnicPlanName} (${ReportExporter.formatMoney(currency, candidate.remainingBalance)})") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "${reg.picnicPlanName} • Due: ${ReportExporter.formatMoney(currency, maxDue)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        color = if (isBelowMin && amountInputText.isNotBlank()) HarvestAmberContainer else MeadowEmeraldContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Settling & Adding to Gross",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isBelowMin && amountInputText.isNotBlank()) HarvestAmber else MeadowEmerald
                            )
                            Text(
                                text = ReportExporter.formatMoney(currency, enteredAmount.coerceAtLeast(0.0)),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isBelowMin && amountInputText.isNotBlank()) HarvestAmber else MeadowEmerald,
                                modifier = Modifier.testTag("settle_amount_display")
                            )
                            Text(
                                text = if (isExtraContribution) {
                                    "Balance after: ${ReportExporter.formatMoney(currency, 0.0)} • Extra +${ReportExporter.formatMoney(currency, extraAmount)}"
                                } else {
                                    "Balance after payment: ${ReportExporter.formatMoney(currency, balanceAfter)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountInputText,
                        onValueChange = { amountInputText = it },
                        label = { Text("Payment Amount ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        isError = amountInputText.isNotBlank() && isBelowMin,
                        supportingText = {
                            if (isBelowMin) {
                                Text(
                                    "Minimum payment is ${ReportExporter.formatMoney(currency, minAmount)}. Default is ${ReportExporter.formatMoney(currency, defaultAmount)}.",
                                    color = adaptiveCrimsonColor()
                                )
                            } else if (isExtraContribution) {
                                Text(
                                    "Includes +${ReportExporter.formatMoney(currency, extraAmount)} extra contribution — allowed."
                                )
                            } else {
                                Text("Default $currency$defaultLabel • Min $currency$minLabel • Any amount ≥ $currency$minLabel allowed")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settle_payment_slider")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickAmounts) { preset ->
                            val label = when (preset) {
                                minLabel -> "$currency$preset Min"
                                defaultLabel -> "$currency$preset Default"
                                else -> "$currency$preset"
                            }
                            FilterChip(
                                selected = enteredAmount == preset.toDouble(),
                                onClick = { amountInputText = preset.toString() },
                                label = { Text(label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("settle_quick_$preset")
                            )
                        }
                        if (maxDue >= minAmount && quickAmounts.none { kotlin.math.abs(it - maxDue) < 0.01 }) {
                            item {
                                FilterChip(
                                    selected = kotlin.math.abs(enteredAmount - maxDue) < 0.01,
                                    onClick = {
                                        amountInputText = String.format(java.util.Locale.US, "%.2f", maxDue).trimEnd('0').trimEnd('.')
                                    },
                                    label = { Text("Due (${ReportExporter.formatMoney(currency, maxDue)})") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (reg != null && !isBelowMin) {
                        onConfirmSettle(reg, settledAmount)
                    }
                },
                enabled = reg != null && !isBelowMin,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MeadowActionGreen,
                    contentColor = androidx.compose.ui.graphics.Color.White
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_settle_slider_button")
            ) {
                Text("Confirm & Settle")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddEditParticipantDialog(
    existing: Participant?,
    plans: List<PicnicPlan>,
    existingNames: List<String>,
    onDismiss: () -> Unit,
    onSaveNew: (String, String, String, String, String, PicnicPlan?, Double, com.example.data.model.AttendanceStatus, Double, com.example.data.model.PaymentMethod, String) -> Unit,
    onSaveEdit: (Participant) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    val defaultFeeText = PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt().toString()
    val minAmount = PicnicFinancialMath.MIN_PAYMENT_AMOUNT
    val minLabel = minAmount.toInt()
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var attendanceStatus by remember { mutableStateOf(existing?.attendanceStatusEnum ?: com.example.data.model.AttendanceStatus.CONFIRMED) }
    var selectedPlan by remember { mutableStateOf(plans.firstOrNull()) }
    var payableText by remember { mutableStateOf(plans.firstOrNull()?.perPersonContribution?.toString() ?: defaultFeeText) }
    var planExpanded by remember { mutableStateOf(false) }

    val isDuplicate = fullName.trim().length >= 2 && existingNames.contains(fullName.trim().lowercase())
    var confirmPayment by remember { mutableStateOf(false) }
    var paidAmountText by remember { mutableStateOf(defaultFeeText) }
    val payable = payableText.toDoubleOrNull() ?: 0.0
    val paidAmount = paidAmountText.toDoubleOrNull() ?: 0.0
    val isPaidBelowMin = confirmPayment && paidAmount < minAmount

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Participant" else "Edit Participant") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("participant_name_input")
                )
                if (isDuplicate) {
                    Surface(color = HarvestAmberContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "Warning: A participant named '${fullName.trim()}' already exists.",
                            style = MaterialTheme.typography.labelSmall,
                            color = HarvestAmber,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                // Attendance Status Selection
                Text("Attendance", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.example.data.model.AttendanceStatus.entries.forEach { status ->
                        val selected = attendanceStatus == status
                        OutlinedButton(
                            onClick = { attendanceStatus = status },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attendance_${status.name.lowercase()}"),
                            shape = RoundedCornerShape(10.dp),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(status.label, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (existing == null && plans.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = planExpanded,
                        onExpandedChange = { planExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedPlan?.name ?: "None (Directory only)",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Enroll in Picnic Plan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = planExpanded,
                            onDismissRequest = { planExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None (Directory only)") },
                                onClick = {
                                    selectedPlan = null
                                    payableText = "0"
                                    planExpanded = false
                                }
                            )
                            plans.forEach { plan ->
                                DropdownMenuItem(
                                    text = { Text("${plan.name} (${plan.perPersonContribution})") },
                                    onClick = {
                                        selectedPlan = plan
                                        payableText = plan.perPersonContribution.toString()
                                        planExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (selectedPlan != null) {
                        OutlinedTextField(
                            value = payableText,
                            onValueChange = { payableText = it },
                            label = { Text("Amount Payable") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = confirmPayment,
                                onCheckedChange = { checked ->
                                    confirmPayment = checked
                                    if (checked && (paidAmountText.toDoubleOrNull() ?: 0.0) < minAmount) {
                                        val parsedPayable = payableText.toDoubleOrNull() ?: 0.0
                                        paidAmountText = if (parsedPayable >= minAmount) {
                                            if (parsedPayable % 1.0 == 0.0) parsedPayable.toInt().toString() else parsedPayable.toString()
                                        } else {
                                            defaultFeeText
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("confirm_payment_checkbox")
                            )
                            Text("Confirm & Record Payment Now", style = MaterialTheme.typography.bodyMedium)
                        }

                        if (confirmPayment) {
                            OutlinedTextField(
                                value = paidAmountText,
                                onValueChange = { paidAmountText = it },
                                label = { Text("Amount Paid Now *") },
                                isError = isPaidBelowMin,
                                supportingText = {
                                    if (isPaidBelowMin) {
                                        Text("Minimum payment is $minLabel. Default is $defaultFeeText.", color = adaptiveCrimsonColor())
                                    } else {
                                        Text("Default $defaultFeeText • Min $minLabel • Any amount ≥ $minLabel allowed")
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("add_participant_paid_amount_input")
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(listOf(300, 500, 750, 1000)) { preset ->
                                    FilterChip(
                                        selected = paidAmount == preset.toDouble(),
                                        onClick = { paidAmountText = preset.toString() },
                                        label = {
                                            Text(
                                                when (preset) {
                                                    minLabel -> "$preset Min"
                                                    PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt() -> "$preset Def"
                                                    else -> "$preset"
                                                }
                                            )
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (existing == null) {
                        val confirmedPaid = if (confirmPayment) paidAmount else 0.0
                        onSaveNew(
                            fullName,
                            "",
                            "",
                            today,
                            "",
                            selectedPlan,
                            payable,
                            attendanceStatus,
                            confirmedPaid,
                            com.example.data.model.PaymentMethod.CASH,
                            if (confirmPayment) "Paid on registration" else ""
                        )
                    } else {
                        onSaveEdit(
                            existing.copy(
                                fullName = fullName,
                                attendanceStatus = attendanceStatus.name
                            )
                        )
                    }
                },
                enabled = fullName.trim().length >= 2 &&
                    (existing != null || selectedPlan == null || ((payableText.toDoubleOrNull() ?: -1.0) >= 0.0 && !isPaidBelowMin)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_participant_button")
            ) {
                Text(if (existing == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BulkAddParticipantsDialog(
    plans: List<PicnicPlan>,
    onDismiss: () -> Unit,
    onConfirm: (List<BulkParticipantEntry>, String, PicnicPlan?, Double) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var rawText by remember { mutableStateOf("") }
    var regDate by remember { mutableStateOf(today) }
    var selectedPlan by remember { mutableStateOf(plans.firstOrNull()) }
    var payableText by remember { mutableStateOf(plans.firstOrNull()?.perPersonContribution?.toString() ?: PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt().toString()) }
    var planExpanded by remember { mutableStateOf(false) }

    val parsedEntries = remember(rawText) {
        rawText.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@mapNotNull null
                val parts = trimmed.split(",").map { it.trim() }
                BulkParticipantEntry(
                    fullName = parts.getOrElse(0) { "" },
                    phone = parts.getOrElse(1) { "" },
                    notes = parts.getOrElse(2) { "" }
                )
            }
            .filter { it.fullName.length >= 2 }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk Add Participants") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Enter one person per line: Full Name, Phone (optional), Notes (optional)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Participant Lines") },
                    placeholder = { Text("Alice Carter, 555-0101, Veg\nBob Lee, 555-0102") },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_participants_input")
                )
                Text(
                    text = "${parsedEntries.size} valid participant(s) detected",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = regDate,
                    onValueChange = { regDate = it },
                    label = { Text("Registration Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (plans.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = planExpanded,
                        onExpandedChange = { planExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedPlan?.name ?: "None (Directory only)",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Enroll All Into Plan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = planExpanded,
                            onDismissRequest = { planExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    selectedPlan = null
                                    payableText = "0"
                                    planExpanded = false
                                }
                            )
                            plans.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.name) },
                                    onClick = {
                                        selectedPlan = p
                                        payableText = p.perPersonContribution.toString()
                                        planExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    if (selectedPlan != null) {
                        OutlinedTextField(
                            value = payableText,
                            onValueChange = { payableText = it },
                            label = { Text("Contribution Per Person") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        parsedEntries,
                        regDate,
                        selectedPlan,
                        payableText.toDoubleOrNull() ?: 0.0
                    )
                },
                enabled = parsedEntries.isNotEmpty(),
                modifier = Modifier.testTag("confirm_bulk_add_button")
            ) {
                Text("Add ${parsedEntries.size}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ParticipantProfileDialog(
    summary: ParticipantSummary,
    payments: List<Payment>,
    allPlans: List<PicnicPlan>,
    currency: String,
    onEnrollInPlan: (PicnicPlan, Double) -> Unit,
    onUpdatePayable: (String, Double) -> Unit,
    onDismiss: () -> Unit
) {
    val p = summary.participant
    val enrolledPlanIds = summary.registrations.map { it.picnicPlanId }.toSet()
    val availablePlans = allPlans.filter { it.id !in enrolledPlanIds }
    var selectedPlan by remember(availablePlans) { mutableStateOf(availablePlans.firstOrNull()) }
    var payableText by remember(selectedPlan) { mutableStateOf(selectedPlan?.perPersonContribution?.toString() ?: PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt().toString()) }
    var planExpanded by remember { mutableStateOf(false) }

    var editingRegId by remember { mutableStateOf<String?>(null) }
    var editPayableText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(p.fullName)
                Text(
                    text = "ID: ${p.id.take(10)} • Registered ${p.registrationDate}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (p.phone.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(p.phone, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (p.address.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(p.address, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (p.notes.isNotBlank()) {
                    Text("Notes: ${p.notes}", style = MaterialTheme.typography.bodySmall)
                }

                HorizontalDivider()
                Text("Picnic Registrations (${summary.registrations.size})", style = MaterialTheme.typography.titleSmall)
                if (summary.registrations.isEmpty()) {
                    Text("Not enrolled in any picnic plan yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    summary.registrations.forEach { reg ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(reg.picnicPlanName, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    PaymentStatusBadge(reg.paymentStatusEnum)
                                }
                                Text(
                                    "Payable: ${ReportExporter.formatMoney(currency, reg.amountPayable)} • Paid: ${ReportExporter.formatMoney(currency, reg.amountPaid)} • Bal: ${ReportExporter.formatMoney(currency, reg.remainingBalance)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (editingRegId == reg.id) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = editPayableText,
                                            onValueChange = { editPayableText = it },
                                            label = { Text("New Payable") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(onClick = {
                                            editPayableText.toDoubleOrNull()?.let { amt ->
                                                onUpdatePayable(reg.id, amt)
                                            }
                                            editingRegId = null
                                        }) { Text("Save") }
                                    }
                                } else {
                                    TextButton(onClick = {
                                        editingRegId = reg.id
                                        editPayableText = reg.amountPayable.toString()
                                    }) {
                                        Text("Edit Payable Fee")
                                    }
                                }
                            }
                        }
                    }
                }

                if (availablePlans.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Enroll in Another Picnic", style = MaterialTheme.typography.titleSmall)
                    ExposedDropdownMenuBox(
                        expanded = planExpanded,
                        onExpandedChange = { planExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedPlan?.name ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Select Plan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = planExpanded,
                            onDismissRequest = { planExpanded = false }
                        ) {
                            availablePlans.forEach { pl ->
                                DropdownMenuItem(
                                    text = { Text(pl.name) },
                                    onClick = {
                                        selectedPlan = pl
                                        payableText = pl.perPersonContribution.toString()
                                        planExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = payableText,
                            onValueChange = { payableText = it },
                            label = { Text("Fee") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            selectedPlan?.let { pl ->
                                onEnrollInPlan(pl, payableText.toDoubleOrNull() ?: 0.0)
                            }
                        }) {
                            Text("Enroll")
                        }
                    }
                }

                HorizontalDivider()
                Text("Payment History (${payments.size})", style = MaterialTheme.typography.titleSmall)
                if (payments.isEmpty()) {
                    Text("No payments recorded yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    payments.forEach { pay ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${pay.paymentDate} • ${pay.methodEnum.label}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                ReportExporter.formatMoney(currency, pay.amount),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = MeadowEmerald
                            )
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
