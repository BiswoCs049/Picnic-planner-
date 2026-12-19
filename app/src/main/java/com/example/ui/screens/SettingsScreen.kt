package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.ui.viewmodel.WorkspaceDataState
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    data: WorkspaceDataState,
    currentAdmin: AdminSession,
    onUpdateSettings: (String, String, String?) -> Unit,
    onSeedSampleData: () -> Unit,
    onFeedback: (String) -> Unit,
    onRequestLogout: () -> Unit
) {
    val context = LocalContext.current
    var workspaceName by remember(data.settings?.workspaceName) {
        mutableStateOf(data.settings?.workspaceName ?: "Meadow Picnic Club")
    }
    var currencySymbol by remember(data.settings?.currencySymbol) {
        mutableStateOf(data.settings?.currencySymbol ?: "$")
    }
    var newSharedKey by remember { mutableStateOf("") }
    var currencyExpanded by remember { mutableStateOf(false) }
    val currencies = listOf("$", "₹", "€", "£")

    val canManageWorkspace = PicnicFinancialMath.canManageAdmins(currentAdmin, data.settings?.superAdminUid)
    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                val backup = JSONObject().apply {
                    put("workspaceName", workspaceName)
                    put("currencySymbol", currencySymbol)
                    put("plansCount", data.plans.size)
                    put("participantsCount", data.participants.size)
                    put("paymentsCount", data.payments.size)
                    put("expensesCount", data.expenses.size)
                    put("plans", JSONArray(data.plans.map { JSONObject().put("id", it.id).put("name", it.name).put("date", it.picnicDate).put("status", it.status) }))
                    put("participants", JSONArray(data.participants.map { JSONObject().put("id", it.id).put("name", it.fullName).put("phone", it.phone) }))
                    put("payments", JSONArray(data.payments.map { JSONObject().put("code", it.transactionCode).put("participant", it.participantName).put("amount", it.amount).put("date", it.paymentDate) }))
                    put("expenses", JSONArray(data.expenses.map { JSONObject().put("title", it.title).put("category", it.category).put("amount", it.amount).put("date", it.expenseDate) }))
                }
                context.contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(backup.toString(2).toByteArray(Charsets.UTF_8))
                    os.flush()
                }
                onFeedback("Workspace JSON backup exported.")
            } catch (e: Exception) {
                onFeedback("Backup export failed: ${e.localizedMessage}")
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Workspace & Shared Auth Settings", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (canManageWorkspace) {
                            "Update workspace branding, currency, or rotate the shared authentication key used by administrators."
                        } else {
                            "Only the Main Super User (Biswo) can rotate the shared authentication key or modify workspace settings."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = workspaceName,
                        onValueChange = { workspaceName = it },
                        enabled = canManageWorkspace,
                        label = { Text("Workspace Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    ExposedDropdownMenuBox(
                        expanded = currencyExpanded && canManageWorkspace,
                        onExpandedChange = { if (canManageWorkspace) currencyExpanded = it }
                    ) {
                        OutlinedTextField(
                            value = currencySymbol,
                            onValueChange = {},
                            readOnly = true,
                            enabled = canManageWorkspace,
                            label = { Text("Currency Symbol") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = currencyExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(
                            expanded = currencyExpanded,
                            onDismissRequest = { currencyExpanded = false }
                        ) {
                            currencies.forEach { sym ->
                                DropdownMenuItem(
                                    text = { Text(sym) },
                                    onClick = {
                                        currencySymbol = sym
                                        currencyExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (canManageWorkspace) {
                        OutlinedTextField(
                            value = newSharedKey,
                            onValueChange = { newSharedKey = it },
                            label = { Text("New Shared Auth Key (leave blank to keep current)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("rotate_shared_key_input")
                        )

                        Button(
                            onClick = {
                                onUpdateSettings(
                                    workspaceName,
                                    currencySymbol,
                                    newSharedKey.takeIf { it.isNotBlank() }
                                )
                                newSharedKey = ""
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Workspace Settings")
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Data Backup & Development Tools", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = { backupLauncher.launch("picnic_planner_backup.json") },
                        modifier = Modifier.fillMaxWidth().testTag("export_backup_button")
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download JSON Backup")
                    }
                    OutlinedButton(
                        onClick = onSeedSampleData,
                        modifier = Modifier.fillMaxWidth().testTag("seed_sample_data_button")
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Load Sample Development Data")
                    }
                }
            }
        }

        item {
            Button(
                onClick = onRequestLogout,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().testTag("settings_logout_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sign Out")
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
