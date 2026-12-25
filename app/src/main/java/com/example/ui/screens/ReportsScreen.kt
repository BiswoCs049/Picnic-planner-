package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicPlan
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.SageSoft
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.util.ExportFormat
import com.example.util.ReportExporter
import com.example.util.ReportType
import java.io.OutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    data: WorkspaceDataState,
    onExportMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val currency = data.settings?.currencySymbol ?: "$"
    val workspaceName = data.settings?.workspaceName ?: "Picnic Planner"

    var selectedType by remember { mutableStateOf(ReportType.PICNIC_SUMMARY) }
    var selectedPlan by remember { mutableStateOf<PicnicPlan?>(null) }
    var planExpanded by remember { mutableStateOf(false) }
    var dateFrom by remember { mutableStateOf("") }
    var dateTo by remember { mutableStateOf("") }
    var pendingFormat by remember { mutableStateOf(ExportFormat.PDF) }

    val filteredParticipants = remember(data.participantSummaries, selectedPlan) {
        if (selectedPlan == null) data.participantSummaries
        else data.participantSummaries.mapNotNull { summary ->
            val planRegs = summary.registrations.filter { it.picnicPlanId == selectedPlan!!.id }
            if (planRegs.isEmpty()) null
            else {
                val payable = planRegs.sumOf { it.amountPayable }
                val paid = planRegs.sumOf { it.amountPaid }
                val rem = (payable - paid).coerceAtLeast(0.0)
                val status = when {
                    rem <= 0.009 -> PaymentStatus.PAID
                    paid > 0.009 -> PaymentStatus.PARTIAL
                    else -> PaymentStatus.PENDING
                }
                summary.copy(
                    registrations = planRegs,
                    totalPayable = payable,
                    totalPaid = paid,
                    remainingBalance = rem,
                    aggregateStatus = status
                )
            }
        }
    }

    val filteredPayments = remember(data.payments, selectedPlan, dateFrom, dateTo) {
        data.payments.filter { p ->
            (selectedPlan == null || p.picnicPlanId == selectedPlan!!.id) &&
                (dateFrom.isBlank() || p.paymentDate >= dateFrom.trim()) &&
                (dateTo.isBlank() || p.paymentDate <= dateTo.trim())
        }
    }

    val filteredExpenses = remember(data.expenses, selectedPlan, dateFrom, dateTo) {
        data.expenses.filter { e ->
            (selectedPlan == null || e.picnicPlanId == selectedPlan!!.id) &&
                (dateFrom.isBlank() || e.expenseDate >= dateFrom.trim()) &&
                (dateTo.isBlank() || e.expenseDate <= dateTo.trim())
        }
    }

    val filteredPlanSummaries = remember(data.planSummaries, selectedPlan) {
        if (selectedPlan == null) data.planSummaries
        else data.planSummaries.filter { it.plan.id == selectedPlan!!.id }
    }

    val reportTable = remember(
        selectedType,
        currency,
        workspaceName,
        selectedPlan,
        dateFrom,
        dateTo,
        filteredParticipants,
        filteredPayments,
        filteredExpenses,
        filteredPlanSummaries
    ) {
        val dateLabel = when {
            dateFrom.isBlank() && dateTo.isBlank() -> "All Dates"
            else -> "${dateFrom.ifBlank { "Start" }} to ${dateTo.ifBlank { "Today" }}"
        }
        ReportExporter.buildReportTable(
            type = selectedType,
            currency = currency,
            workspaceName = workspaceName,
            picnicLabel = selectedPlan?.name ?: "All Picnics",
            dateRangeLabel = dateLabel,
            participants = filteredParticipants,
            payments = filteredPayments,
            expenses = filteredExpenses,
            planSummaries = filteredPlanSummaries
        )
    }

    fun writeReport(format: ExportFormat, os: OutputStream) {
        when (format) {
            ExportFormat.PDF -> ReportExporter.writePdf(reportTable, os)
            ExportFormat.EXCEL -> ReportExporter.writeXlsx(reportTable, os)
            ExportFormat.CSV -> ReportExporter.writeCsv(reportTable, os)
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    writeReport(pendingFormat, os)
                }
                onExportMessage("${pendingFormat.label} report saved successfully.")
            } catch (e: Exception) {
                onExportMessage("Export failed: ${e.localizedMessage}")
            }
        }
    }

    fun shareReport(format: ExportFormat) {
        try {
            val filename = "picnic_${selectedType.name.lowercase()}.${format.extension}"
            val uri = ReportExporter.createShareableCacheFile(context, filename) { os ->
                writeReport(format, os)
            }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, reportTable.title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${format.label} Report"))
        } catch (e: Exception) {
            onExportMessage("Share failed: ${e.localizedMessage}")
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reports_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Report Type", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReportType.entries) { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.label) },
                        modifier = Modifier.testTag("report_type_${type.name.lowercase()}")
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = planExpanded,
                        onExpandedChange = { planExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = selectedPlan?.name ?: "All Picnic Plans",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Filter by Picnic Plan") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = planExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = planExpanded,
                            onDismissRequest = { planExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Picnic Plans") },
                                onClick = {
                                    selectedPlan = null
                                    planExpanded = false
                                }
                            )
                            data.plans.forEach { pl ->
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
            }
        }

        // Export Actions
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Export & Share Report", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                pendingFormat = ExportFormat.PDF
                                saveLauncher.launch("picnic_report_${selectedType.name.lowercase()}.pdf")
                            },
                            modifier = Modifier.weight(1f).testTag("export_pdf_button")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        Button(
                            onClick = {
                                pendingFormat = ExportFormat.EXCEL
                                saveLauncher.launch("picnic_report_${selectedType.name.lowercase()}.xlsx")
                            },
                            modifier = Modifier.weight(1f).testTag("export_excel_button")
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Excel")
                        }
                        Button(
                            onClick = {
                                pendingFormat = ExportFormat.CSV
                                saveLauncher.launch("picnic_report_${selectedType.name.lowercase()}.csv")
                            },
                            modifier = Modifier.weight(1f).testTag("export_csv_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("CSV")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportFormat.entries.forEach { fmt ->
                            OutlinedButton(
                                onClick = { shareReport(fmt) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share ${fmt.extension.uppercase()}")
                            }
                        }
                    }
                }
            }
        }

        // Live Report Table Preview
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = reportTable.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("report_preview_title")
                    )
                    Text(
                        reportTable.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (reportTable.summaryLines.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                reportTable.summaryLines.forEach { (k, v) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(k, style = MaterialTheme.typography.bodySmall)
                                        Text(v, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    if (reportTable.rows.isEmpty()) {
                        Text(
                            "No matching records for the selected filters.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                reportTable.headers.forEach { h ->
                                    Text(
                                        text = h,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(110.dp)
                                    )
                                }
                            }
                            HorizontalDivider()
                            reportTable.rows.take(50).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    row.forEach { cell ->
                                        Text(
                                            text = cell,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.width(110.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
