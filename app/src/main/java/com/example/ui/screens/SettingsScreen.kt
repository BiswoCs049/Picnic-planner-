package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.remote.TrustedDeviceStatus
import com.example.ui.components.ThemePickerGrid
import com.example.ui.theme.AppTheme
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.util.InviteLinkHelper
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
    onRequestLogout: () -> Unit,
    isDarkTheme: Boolean = true,
    onToggleDarkTheme: (Boolean) -> Unit = {},
    selectedTheme: AppTheme = AppTheme.LAVENDER,
    onSelectTheme: (AppTheme) -> Unit = {},
    isPetalRainEnabled: Boolean = true,
    onTogglePetalRain: (Boolean) -> Unit = {},
    trustedDeviceStatus: TrustedDeviceStatus? = null,
    onTrustThisDevice: () -> Unit = {},
    onRevokeTrustedDevice: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showInviteDialog by remember { mutableStateOf(false) }
    var workspaceName by remember(data.settings?.workspaceName) {
        mutableStateOf(data.settings?.workspaceName ?: "Meadow Picnic Club")
    }
    var currencySymbol by remember(data.settings?.currencySymbol) {
        mutableStateOf(data.settings?.currencySymbol ?: "$")
    }
    var newSharedKey by remember { mutableStateOf("") }
    var currencyExpanded by remember { mutableStateOf(false) }
    var previewTheme by remember { mutableStateOf<AppTheme?>(null) }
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Theme & Visual Comfort", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.DarkMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text("${selectedTheme.label} Dark Mode", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (isDarkTheme) "Deep ${selectedTheme.label} night palette active" else "Bright ${selectedTheme.label} light palette active",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("theme_mode_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Spa,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Column {
                                Text("Ambient ${selectedTheme.label} Petals", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Soft falling petals matched to your active theme",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = isPetalRainEnabled,
                            onCheckedChange = onTogglePetalRain,
                            modifier = Modifier.testTag("petal_rain_switch")
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    ThemePickerGrid(
                        selectedTheme = selectedTheme,
                        previewTheme = previewTheme,
                        onPreviewTheme = { candidate ->
                            previewTheme = if (candidate == selectedTheme) null else candidate
                        },
                        onSelectTheme = { chosen ->
                            previewTheme = null
                            onSelectTheme(chosen)
                            onFeedback("Theme applied: ${chosen.label}")
                        },
                        onResetDefault = {
                            previewTheme = null
                            onSelectTheme(AppTheme.DEFAULT)
                            onFeedback("Reset to default theme: ${AppTheme.DEFAULT.label}")
                        }
                    )
                }
            }
        }

        if (canManageWorkspace) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    modifier = Modifier.testTag("trusted_device_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.PhonelinkLock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Trusted Device Lock", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = "Only your single registered phone can open Picnic Planner without a password. Any other device or account must enter Admin ID, Password, and Shared Key.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        when (val status = trustedDeviceStatus) {
                            is TrustedDeviceStatus.ThisDeviceTrusted -> {
                                Surface(
                                    color = MeadowEmeraldContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("trusted_device_status_active")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MeadowEmerald)
                                        Column {
                                            Text("This Device Is Trusted", style = MaterialTheme.typography.labelLarge, color = MeadowEmerald, fontWeight = FontWeight.Bold)
                                            Text(status.record.deviceLabel, style = MaterialTheme.typography.bodySmall, color = MeadowEmerald)
                                        }
                                    }
                                }
                                OutlinedButton(
                                    onClick = onRevokeTrustedDevice,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("revoke_trusted_device_button")
                                ) {
                                    Text("Revoke Trusted Device (Require Password Everywhere)")
                                }
                            }
                            is TrustedDeviceStatus.OtherDeviceTrusted -> {
                                Surface(
                                    color = HarvestAmberContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("trusted_device_status_other")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Bound to Another Device", style = MaterialTheme.typography.labelLarge, color = HarvestAmber, fontWeight = FontWeight.Bold)
                                        Text("Currently trusted: ${status.record.deviceLabel}. This device requires ID & password.", style = MaterialTheme.typography.bodySmall, color = HarvestAmber)
                                    }
                                }
                                Button(
                                    onClick = onTrustThisDevice,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("trust_current_device_button")
                                ) {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Transfer Trust to This Device")
                                }
                                OutlinedButton(
                                    onClick = onRevokeTrustedDevice,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("revoke_trusted_device_button")
                                ) {
                                    Text("Revoke Trusted Device")
                                }
                            }
                            else -> {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("trusted_device_status_none")
                                ) {
                                    Text(
                                        text = "No trusted device registered yet. All devices currently require Admin ID, Password, and Shared Key.",
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                                Button(
                                    onClick = onTrustThisDevice,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("trust_current_device_button")
                                ) {
                                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Trust This Device (No Password Here)")
                                }
                            }
                        }
                    }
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Workspace & Shared Auth Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("save_settings_button")
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Workspace Settings", fontWeight = FontWeight.SemiBold)
                        }
                    }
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("App Download & Invite Links", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Share an instant app deep link (picnicplanner://invite) and QR code, or configure your GitHub Pages / custom URL for download.html.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(
                                AnnotatedString(
                                    InviteLinkHelper.buildDeepLinkUri(
                                        workspaceName = workspaceName,
                                        mode = com.example.util.InviteMode.REQUEST_ACCESS
                                    )
                                )
                            )
                            onFeedback("App deep link copied!")
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_copy_download_page_button")
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy App Invite Deep Link")
                    }
                    Button(
                        onClick = { showInviteDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_open_invite_dialog")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Invite QR & Link Generator")
                    }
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Data Backup & Development Tools", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(
                        onClick = { backupLauncher.launch("picnic_planner_backup.json") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_backup_button")
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download JSON Backup")
                    }
                    OutlinedButton(
                        onClick = onSeedSampleData,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("seed_sample_data_button")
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
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("settings_logout_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sign Out", fontWeight = FontWeight.SemiBold)
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showInviteDialog) {
        ShareInviteDialog(
            workspaceName = workspaceName,
            targetAdmin = null,
            onDismiss = { showInviteDialog = false },
            onFeedback = onFeedback
        )
    }
}
