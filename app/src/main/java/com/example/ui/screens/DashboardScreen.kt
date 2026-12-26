package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdminSession
import com.example.ui.components.CollectionProgressChartCard
import com.example.ui.components.EmptyMeadowState
import com.example.ui.components.ExpenseBreakdownChartCard
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.PaymentStatusBadge
import com.example.ui.components.PicnicStatusBadge
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.SageMedium
import com.example.ui.theme.SageSoft
import com.example.ui.theme.adaptiveAmberColor
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.theme.adaptiveEmeraldColor
import com.example.ui.theme.adaptiveSkyColor
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.util.ReportExporter

@Composable
fun DashboardScreen(
    data: WorkspaceDataState,
    currentAdmin: AdminSession,
    onNavigatePlans: () -> Unit,
    onNavigateParticipants: () -> Unit,
    onNavigatePayments: () -> Unit,
    onNavigateExpenses: () -> Unit,
    onSeedSampleData: () -> Unit
) {
    val dash = data.dashboard
    val currency = data.settings?.currencySymbol ?: "$"
    val workspaceName = data.settings?.workspaceName ?: "Picnic Planner"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Editorial Hero Card
        item {
            val themePalette = com.example.ui.theme.LocalAppThemePalette.current
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = themePalette.heroGradient.first()),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
            ) {
                Box {
                    Image(
                        painter = painterResource(id = R.drawable.img_picnic_hero),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(186.dp)
                            .clip(MaterialTheme.shapes.extraLarge),
                        contentScale = ContentScale.Crop,
                        alpha = 0.30f
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    themePalette.heroGradient.mapIndexed { idx, color ->
                                        color.copy(alpha = if (idx == 0) 0.88f else 0.62f)
                                    }
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                        ) {
                            Text(
                                text = "${currentAdmin.roleEnum.label} • ${currentAdmin.effectiveUsername}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Text(
                            text = workspaceName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Real-time group funds, participant collections, and picnic logistics synced across ${dash.totalAdmins} admin(s).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onNavigatePayments,
                                shape = MaterialTheme.shapes.small,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = themePalette.heroGradient.first()),
                                modifier = Modifier.testTag("dash_record_payment_btn")
                            ) {
                                Text("Record Payment", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = onNavigatePlans,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                modifier = Modifier.testTag("dash_new_plan_btn")
                            ) {
                                Text("Picnic Plans")
                            }
                        }
                    }
                }
            }
        }

        // Empty workspace quick-start card
        if (data.plans.isEmpty() && data.participants.isEmpty()) {
            item {
                EmptyMeadowState(
                    title = "Welcome to $workspaceName",
                    subtitle = "Start by creating a picnic plan and adding participants, or load sample development data to explore all reports, charts, and receipts.",
                    actionLabel = "Load Sample Picnic Data",
                    onAction = onSeedSampleData
                )
            }
        }

        // 7 Real-time KPI Metrics (2-column grid rows)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val emerald = adaptiveEmeraldColor()
                val crimson = adaptiveCrimsonColor()
                val amber = adaptiveAmberColor()
                val sky = adaptiveSkyColor()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Total Collected",
                        value = ReportExporter.formatMoney(currency, dash.totalCollected),
                        subtitle = "From ${data.payments.count { !it.voided }} payments",
                        icon = Icons.Rounded.Payments,
                        accentColor = emerald,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigatePayments)
                    )
                    KpiMetricCard(
                        title = "Pending Payments",
                        value = ReportExporter.formatMoney(currency, dash.totalPending),
                        subtitle = "${dash.pendingCount + dash.partialCount} unsettled",
                        icon = Icons.Rounded.HourglassTop,
                        accentColor = crimson,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigateParticipants)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Total Expenses",
                        value = ReportExporter.formatMoney(currency, dash.totalExpenses),
                        subtitle = "${data.expenses.size} entries",
                        icon = Icons.Rounded.Receipt,
                        accentColor = amber,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigateExpenses)
                    )
                    KpiMetricCard(
                        title = "Remaining Balance",
                        value = ReportExporter.formatMoney(currency, dash.remainingBalance),
                        subtitle = "Collection − Expenses",
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = if (dash.remainingBalance >= 0) MaterialTheme.colorScheme.primary else crimson,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        title = "Participants",
                        value = dash.totalParticipants.toString(),
                        subtitle = "${dash.paidCount} fully paid",
                        icon = Icons.Rounded.Groups,
                        accentColor = sky,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigateParticipants)
                    )
                    KpiMetricCard(
                        title = "Picnic Plans",
                        value = dash.totalPlans.toString(),
                        subtitle = "${dash.upcomingPlans.size} active/draft",
                        icon = Icons.Rounded.Event,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .weight(1f)
                            .clickable(onClick = onNavigatePlans)
                    )
                }
                KpiMetricCard(
                    title = "Active Administrators",
                    value = dash.totalAdmins.toString(),
                    subtitle = "Multi-admin real-time sync enabled",
                    icon = Icons.Rounded.AdminPanelSettings,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Charts
        item {
            CollectionProgressChartCard(
                totalPayable = dash.totalPayable,
                totalCollected = dash.totalCollected,
                paidCount = dash.paidCount,
                partialCount = dash.partialCount,
                pendingCount = dash.pendingCount,
                currency = currency
            )
        }

        item {
            ExpenseBreakdownChartCard(
                expenseByCategory = dash.expenseByCategory,
                totalExpenses = dash.totalExpenses,
                currency = currency
            )
        }

        // Upcoming Picnic Plans
        item {
            SectionCard(
                title = "Upcoming & Draft Picnics",
                actionLabel = "View All",
                onAction = onNavigatePlans
            ) {
                if (dash.upcomingPlans.isEmpty()) {
                    Text(
                        "No upcoming picnic plans yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dash.upcomingPlans.forEachIndexed { i, summary ->
                        if (i > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(summary.plan.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${summary.plan.picnicDate} • ${summary.plan.destination}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${summary.registrations.size} people • Net: ${ReportExporter.formatMoney(currency, summary.remainingFund)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            PicnicStatusBadge(summary.plan.statusEnum)
                        }
                    }
                }
            }
        }

        // Recent Payment Activities
        item {
            SectionCard(
                title = "Recent Payment Activity",
                actionLabel = "All Payments",
                onAction = onNavigatePayments
            ) {
                if (dash.recentPayments.isEmpty()) {
                    Text(
                        "No payments recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dash.recentPayments.forEachIndexed { i, pay ->
                        if (i > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pay.participantName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${pay.picnicPlanName} • ${pay.paymentDate} • ${pay.methodEnum.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "+${ReportExporter.formatMoney(currency, pay.amount)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = adaptiveEmeraldColor(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Recent Registrations
        item {
            SectionCard(
                title = "Recent Participant Registrations",
                actionLabel = "All People",
                onAction = onNavigateParticipants
            ) {
                if (dash.recentParticipants.isEmpty()) {
                    Text(
                        "No participants registered yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    dash.recentParticipants.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.participant.fullName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Registered ${item.participant.registrationDate} • Bal: ${ReportExporter.formatMoney(currency, item.remainingBalance)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            PaymentStatusBadge(item.aggregateStatus)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun SectionCard(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
            content()
        }
    }
}
