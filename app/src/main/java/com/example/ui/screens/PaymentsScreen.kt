package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PaymentValidationResult
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyMeadowState
import com.example.ui.components.PaymentStatusBadge
import com.example.ui.components.SearchInputBar
import com.example.ui.theme.BerryCrimson
import com.example.ui.theme.BerryCrimsonContainer
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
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
fun PaymentsScreen(
    data: WorkspaceDataState,
    onRecordPayment: (PicnicParticipant, Double, String, PaymentMethod, String, String, Boolean) -> Unit,
    onUpdatePayment: (Payment, Double, String, PaymentMethod, String, String, Boolean) -> Unit,
    onDeletePayment: (Payment) -> Unit,
    onViewReceipt: (Payment) -> Unit
) {
    val currency = data.settings?.currencySymbol ?: "$"
    var search by remember { mutableStateOf("") }
    var dateFrom by remember { mutableStateOf("") }
    var dateTo by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<PaymentStatus?>(null) }

    var showRecordDialog by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<Payment?>(null) }
    var deletingPayment by remember { mutableStateOf<Payment?>(null) }

    val activeRegs = remember(data.registrations) { data.registrations.filter { it.active } }
    val regById = remember(data.registrations) { data.registrations.associateBy { it.id } }

    val filtered = remember(data.payments, search, dateFrom, dateTo, statusFilter, regById) {
        data.payments.filter { p ->
            !p.voided &&
                (search.isBlank() ||
                    p.participantName.contains(search, ignoreCase = true) ||
                    p.transactionCode.contains(search, ignoreCase = true) ||
                    p.picnicPlanName.contains(search, ignoreCase = true)) &&
                (dateFrom.isBlank() || p.paymentDate >= dateFrom.trim()) &&
                (dateTo.isBlank() || p.paymentDate <= dateTo.trim()) &&
                (statusFilter == null || regById[p.registrationId]?.paymentStatusEnum == statusFilter)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("payments_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val collectionSummary = remember(data.payments) {
                PicnicFinancialMath.computeCollectionSummary(data.payments)
            }
            val minLabel = PicnicFinancialMath.MIN_PAYMENT_AMOUNT.toInt()
            val defaultLabel = PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt()

            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MeadowEmerald.copy(alpha = 0.28f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(
                                MeadowEmeraldContainer,
                                MeadowEmeraldContainer.copy(alpha = 0.65f)
                            )
                        )
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total Collected", style = MaterialTheme.typography.labelMedium, color = MeadowEmerald)
                                Text(
                                    text = ReportExporter.formatMoney(currency, data.dashboard.totalCollected),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MeadowEmerald,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Pending", style = MaterialTheme.typography.labelMedium, color = BerryCrimson)
                                Text(
                                    text = ReportExporter.formatMoney(currency, data.dashboard.totalPending),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = BerryCrimson,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        HorizontalDivider(color = MeadowEmerald.copy(alpha = 0.16f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                val extraSuffix = if (collectionSummary.extraCount > 0) " • ${collectionSummary.extraCount} extra" else ""
                                Text(
                                    text = "${collectionSummary.count} txn(s) • Avg ${ReportExporter.formatMoney(currency, collectionSummary.averageAmount)}$extraSuffix",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeadowEmerald,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (collectionSummary.count > 0) {
                                        "Range: ${ReportExporter.formatMoney(currency, collectionSummary.minAmount)} – ${ReportExporter.formatMoney(currency, collectionSummary.maxAmount)}"
                                    } else {
                                        "Flexible: pay any amount ≥ $currency$minLabel"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, MeadowEmerald.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "Min $currency$minLabel • Default $currency$defaultLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeadowEmerald,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = { showRecordDialog = true },
                enabled = activeRegs.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("record_payment_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (activeRegs.isEmpty()) "Enroll Participants First" else "Record New Payment", fontWeight = FontWeight.SemiBold)
            }
        }

        item {
            SearchInputBar(
                query = search,
                onQueryChange = { search = it },
                placeholder = "Search by participant, txn ID, or picnic...",
                testTag = "payment_search_input"
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = dateFrom,
                    onValueChange = { dateFrom = it },
                    label = { Text("From (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = dateTo,
                    onValueChange = { dateTo = it },
                    label = { Text("To (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = statusFilter == null,
                        onClick = { statusFilter = null },
                        label = { Text("All (${filtered.size})") }
                    )
                }
                items(PaymentStatus.entries) { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text("Reg: ${st.label}") }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyMeadowState(
                    title = "No Payment Transactions",
                    subtitle = if (activeRegs.isEmpty()) {
                        "Create a picnic plan and enroll participants before recording payments."
                    } else {
                        "Record partial or full payments from enrolled participants and generate PDF receipts."
                    },
                    actionLabel = if (activeRegs.isNotEmpty()) "Record Payment" else null,
                    onAction = if (activeRegs.isNotEmpty()) ({ showRecordDialog = true }) else null
                )
            }
        } else {
            items(filtered, key = { it.id }) { pay ->
                val reg = regById[pay.registrationId]
                PaymentCard(
                    payment = pay,
                    regStatus = reg?.paymentStatusEnum,
                    currency = currency,
                    onReceipt = { onViewReceipt(pay) },
                    onEdit = { editingPayment = pay },
                    onDelete = { deletingPayment = pay }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showRecordDialog && activeRegs.isNotEmpty()) {
        RecordEditPaymentDialog(
            existing = null,
            registrations = activeRegs,
            currency = currency,
            onDismiss = { showRecordDialog = false },
            onSaveNew = { reg, amt, date, method, ref, desc, overAuth ->
                onRecordPayment(reg, amt, date, method, ref, desc, overAuth)
                showRecordDialog = false
            },
            onSaveEdit = { _, _, _, _, _, _ -> }
        )
    }

    editingPayment?.let { target ->
        RecordEditPaymentDialog(
            existing = target,
            registrations = activeRegs,
            currency = currency,
            onDismiss = { editingPayment = null },
            onSaveNew = { _, _, _, _, _, _, _ -> },
            onSaveEdit = { amt, date, method, ref, desc, overAuth ->
                onUpdatePayment(target, amt, date, method, ref, desc, overAuth)
                editingPayment = null
            }
        )
    }

    deletingPayment?.let { target ->
        ConfirmActionDialog(
            title = "Delete Payment ${target.transactionCode}?",
            message = "Deleting ${ReportExporter.formatMoney(currency, target.amount)} from ${target.participantName} will automatically recalculate their remaining balance and audit log.",
            confirmLabel = "Delete & Recalculate",
            onConfirm = {
                onDeletePayment(target)
                deletingPayment = null
            },
            onDismiss = { deletingPayment = null }
        )
    }
}

@Composable
private fun PaymentCard(
    payment: Payment,
    regStatus: PaymentStatus?,
    currency: String,
    onReceipt: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("payment_card_${payment.id}"),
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
                    Text(payment.participantName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${payment.transactionCode} • ${payment.picnicPlanName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "+${ReportExporter.formatMoney(currency, payment.amount)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = adaptiveEmeraldColor(),
                        fontWeight = FontWeight.Bold
                    )
                    if (payment.overpaymentAuthorized) {
                        Surface(
                            color = HarvestAmberContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Extra",
                                style = MaterialTheme.typography.labelSmall,
                                color = HarvestAmber,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${payment.paymentDate} • ${payment.methodEnum.label}${if (payment.reference.isNotBlank()) " (${payment.reference})" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "By ${payment.recordedByUsername}${if (payment.description.isNotBlank()) " • ${payment.description}" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (regStatus != null) {
                    PaymentStatusBadge(regStatus)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onReceipt, modifier = Modifier.testTag("receipt_btn_${payment.id}")) {
                    Icon(Icons.AutoMirrored.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Receipt")
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit payment", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete payment", tint = adaptiveCrimsonColor())
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordEditPaymentDialog(
    existing: Payment?,
    registrations: List<PicnicParticipant>,
    currency: String,
    onDismiss: () -> Unit,
    onSaveNew: (PicnicParticipant, Double, String, PaymentMethod, String, String, Boolean) -> Unit,
    onSaveEdit: (Double, String, PaymentMethod, String, String, Boolean) -> Unit
) {
    val today = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var selectedReg by remember {
        mutableStateOf(
            if (existing != null) registrations.firstOrNull { it.id == existing.registrationId } ?: registrations.firstOrNull()
            else registrations.firstOrNull { it.remainingBalance > 0.0 } ?: registrations.firstOrNull()
        )
    }
    var regExpanded by remember { mutableStateOf(false) }

    val defaultAmountText = PicnicFinancialMath.formatCompactAmount(PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT)
    val minAmountLabel = PicnicFinancialMath.MIN_PAYMENT_AMOUNT.toInt()
    val quickAmounts = remember { PicnicFinancialMath.quickPaymentOptions() }

    var amountText by remember {
        mutableStateOf(
            existing?.amount?.let { PicnicFinancialMath.formatCompactAmount(it) } ?: defaultAmountText
        )
    }
    var dateText by remember { mutableStateOf(existing?.paymentDate ?: today) }
    var method by remember { mutableStateOf(existing?.methodEnum ?: PaymentMethod.UPI) }
    var reference by remember { mutableStateOf(existing?.reference ?: "") }
    var description by remember { mutableStateOf(existing?.description ?: "") }

    val parsedAmount = amountText.toDoubleOrNull() ?: Double.NaN
    val maxBeforeExtra = if (existing == null) {
        selectedReg?.remainingBalance ?: 0.0
    } else {
        (selectedReg?.remainingBalance ?: 0.0) + existing.amount
    }
    val validation = PicnicFinancialMath.validatePaymentInput(
        amount = parsedAmount,
        remainingBalance = maxBeforeExtra,
        currency = currency
    )
    val isBelowMin = !validation.isValid
    val exceedsBalance = validation is PaymentValidationResult.ValidExtra
    val resolvedOverpaymentAuth = (existing?.overpaymentAuthorized == true) || exceedsBalance
    val isValid = validation.isValid && selectedReg != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Record Payment" else "Edit Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existing == null) {
                    ExposedDropdownMenuBox(
                        expanded = regExpanded,
                        onExpandedChange = { regExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedReg?.let { "${it.participantName} — ${it.picnicPlanName}" } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Participant & Picnic *") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = regExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = regExpanded,
                            onDismissRequest = { regExpanded = false }
                        ) {
                            registrations.forEach { reg ->
                                DropdownMenuItem(
                                    text = {
                                        Text("${reg.participantName} (${reg.picnicPlanName}) • Bal: ${ReportExporter.formatMoney(currency, reg.remainingBalance)}")
                                    },
                                    onClick = {
                                        selectedReg = reg
                                        regExpanded = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        "${existing.participantName} • ${existing.picnicPlanName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                selectedReg?.let { reg ->
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "Payable: ${ReportExporter.formatMoney(currency, reg.amountPayable)} • Paid: ${ReportExporter.formatMoney(currency, reg.amountPaid)} • Remaining: ${ReportExporter.formatMoney(currency, reg.remainingBalance)}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Payment Amount ($currency) *") },
                    supportingText = {
                        Text("Default: $currency$defaultAmountText • Min: $currency$minAmountLabel • Any amount ≥ $currency$minAmountLabel allowed")
                    },
                    isError = amountText.isNotBlank() && isBelowMin,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("payment_amount_input")
                )

                Text("Quick Select", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickAmounts) { preset ->
                        val label = when (preset) {
                            minAmountLabel -> "$currency$preset Min"
                            PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt() -> "$currency$preset Default"
                            else -> "$currency$preset"
                        }
                        FilterChip(
                            selected = parsedAmount == preset.toDouble(),
                            onClick = { amountText = preset.toString() },
                            label = { Text(label) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("quick_amount_$preset")
                        )
                    }
                }

                if (isBelowMin) {
                    Surface(
                        color = BerryCrimsonContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BerryCrimson.copy(alpha = 0.25f)),
                        modifier = Modifier.testTag("payment_min_error_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = BerryCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = validation.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = BerryCrimson
                            )
                        }
                    }
                } else {
                    Surface(
                        color = MeadowEmeraldContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MeadowEmerald.copy(alpha = 0.25f)),
                        modifier = Modifier.testTag(if (exceedsBalance) "payment_extra_info_banner" else "payment_valid_info_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MeadowEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = validation.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MeadowEmerald
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Payment Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(PaymentMethod.entries) { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("Transaction Reference (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val reg = selectedReg ?: return@Button
                    if (existing == null) {
                        onSaveNew(reg, parsedAmount, dateText, method, reference, description, resolvedOverpaymentAuth)
                    } else {
                        onSaveEdit(parsedAmount, dateText, method, reference, description, resolvedOverpaymentAuth)
                    }
                },
                enabled = isValid,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("save_payment_button")
            ) {
                Text(if (existing == null) "Record Payment" else "Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
