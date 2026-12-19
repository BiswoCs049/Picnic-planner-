package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminAccount
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.ui.components.AdminRoleBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.BerryCrimson
import com.example.ui.theme.BerryCrimsonContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import com.example.ui.theme.SageSoft
import androidx.compose.material3.Surface
import com.example.ui.viewmodel.WorkspaceDataState

@Composable
fun AdminManagementScreen(
    data: WorkspaceDataState,
    currentAdmin: AdminSession,
    onCreateAdmin: (String, String, String, AdminRole, String) -> Unit,
    onToggleActive: (AdminAccount, Boolean) -> Unit,
    onDeleteAdmin: (AdminAccount) -> Unit,
    onChangePassword: (String, String) -> Unit
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var deletingAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    val canManageUsers = PicnicFinancialMath.canManageAdmins(currentAdmin, data.settings?.superAdminUid)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SageSoft.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ForestPrimary,
                        modifier = Modifier.size(42.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.PersonAdd,
                                contentDescription = null,
                                tint = androidx.compose.ui.graphics.Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Super Admin: biswo.py", style = MaterialTheme.typography.titleSmall, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            AdminRoleBadge(AdminRole.SUPER_ADMIN)
                        }
                        Text(
                            "Only 1 Super Admin (biswo.py) exists in the system. All other team members are standard Admins.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (!canManageUsers) {
            item {
                Text(
                    text = "Only the Main Super User (Biswo) can add or remove users and super users.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (canManageUsers) {
                    Button(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.weight(1f).testTag("create_admin_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add User / Admin")
                    }
                }
                OutlinedButton(
                    onClick = { showChangePasswordDialog = true },
                    modifier = Modifier.weight(1f).testTag("change_password_button")
                ) {
                    Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change Password")
                }
            }
        }

        items(data.admins, key = { it.accountKey }) { account ->
            val isSelf = account.accountKey == currentAdmin.accountKey
            val isMaster = PicnicFinancialMath.isMasterSuperAdmin(account.email, account.username, account.accountKey)
            val effectiveDisplayName = if (isMaster) "biswo.py" else account.displayName
            val effectiveUsername = if (isMaster) "biswo.py" else account.username
            val effectiveRole = if (isMaster) AdminRole.SUPER_ADMIN else AdminRole.ADMIN

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${effectiveDisplayName}${if (isSelf) " (You)" else ""}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "@${effectiveUsername}${if (account.email.isNotBlank()) " • ${account.email}" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AdminRoleBadge(effectiveRole)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(
                                label = if (account.active) "Active" else "Disabled",
                                bg = if (account.active) MeadowEmeraldContainer else BerryCrimsonContainer,
                                fg = if (account.active) MeadowEmerald else BerryCrimson
                            )
                            StatusPill(
                                label = if (account.linkedUid.isNotBlank()) "Linked" else "Pending Sign-In",
                                bg = MaterialTheme.colorScheme.surfaceVariant,
                                fg = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val isMasterTarget = PicnicFinancialMath.isMasterSuperAdmin(
                            account.email,
                            account.username,
                            account.accountKey
                        )
                        if (canManageUsers && !isSelf && !isMasterTarget) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = account.active,
                                    onCheckedChange = { onToggleActive(account, it) },
                                    modifier = Modifier.testTag("toggle_active_${account.accountKey}")
                                )
                                IconButton(
                                    onClick = { deletingAdmin = account },
                                    modifier = Modifier.testTag("delete_admin_${account.accountKey}")
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete admin", tint = BerryCrimson)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCreateDialog) {
        CreateAdminDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { user, display, email, role, pass ->
                onCreateAdmin(user, display, email, role, pass)
                showCreateDialog = false
            }
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            onDismiss = { showChangePasswordDialog = false },
            onSave = { current, next ->
                onChangePassword(current, next)
                showChangePasswordDialog = false
            }
        )
    }

    deletingAdmin?.let { target ->
        ConfirmActionDialog(
            title = "Delete Admin '${target.username}'?",
            message = "This immediately revokes '${target.username}' from accessing Picnic Planner.",
            confirmLabel = "Delete Admin",
            onConfirm = {
                onDeleteAdmin(target)
                deletingAdmin = null
            },
            onDismiss = { deletingAdmin = null }
        )
    }
}

@Composable
private fun CreateAdminDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, AdminRole, String) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(AdminRole.ADMIN) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Administrator") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "The new admin will sign in with Google + this username/password + the workspace shared key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username (3+ chars) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_admin_username")
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google Email (optional lock)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Initial Password (6+ chars) *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.LockReset, contentDescription = null, tint = ForestPrimary, modifier = Modifier.size(20.dp))
                        Column {
                            Text("Assigned Role: Admin", style = MaterialTheme.typography.labelMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("Only biswo.py is Super Admin. New accounts receive standard Admin privileges.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(username, displayName, email, AdminRole.ADMIN, password) },
                enabled = username.trim().length >= 3 && displayName.trim().isNotEmpty() && password.length >= 6,
                modifier = Modifier.testTag("confirm_create_admin")
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }

    val valid = currentPass.isNotEmpty() && newPass.length >= 6 && newPass == confirmPass

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change My Password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = currentPass,
                    onValueChange = { currentPass = it },
                    label = { Text("Current Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("New Password (6+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Confirm New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(currentPass, newPass) },
                enabled = valid,
                modifier = Modifier.testTag("confirm_change_password")
            ) {
                Text("Update Password")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
