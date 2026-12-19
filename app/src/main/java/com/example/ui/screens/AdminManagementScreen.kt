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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.SageMedium
import com.example.ui.theme.SageSoft
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.viewmodel.WorkspaceDataState

@Composable
fun AdminManagementScreen(
    data: WorkspaceDataState,
    currentAdmin: AdminSession,
    onCreateAdmin: (String, String, String, AdminRole, String) -> Unit,
    onToggleActive: (AdminAccount, Boolean) -> Unit,
    onDeleteAdmin: (AdminAccount) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onConfigureAdmin: (AdminAccount, String, String, String?) -> Unit = { _, _, _, _ -> }
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var deletingAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var configuringAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    val canManageUsers = PicnicFinancialMath.canManageAdmins(currentAdmin, data.settings?.superAdminUid)

    val visibleAdmins = remember(data.admins) {
        data.admins.filterNot { acct ->
            val slug = (acct.username + acct.accountKey + acct.displayName + acct.email)
                .lowercase()
                .replace(Regex("[^a-z0-9]"), "")
            slug.contains("alokkumar") && !PicnicFinancialMath.isMasterSuperAdmin(acct.email, acct.username, acct.accountKey)
        }
    }
    val superAdminAccounts = remember(visibleAdmins) {
        visibleAdmins.filter {
            PicnicFinancialMath.isMasterSuperAdmin(it.email, it.username, it.accountKey) ||
                it.accountKey == "super_dummy" || it.accountKey == "superadmin"
        }
    }
    val standardAdminAccounts = remember(visibleAdmins) {
        visibleAdmins.filterNot {
            PicnicFinancialMath.isMasterSuperAdmin(it.email, it.username, it.accountKey) ||
                it.accountKey == "super_dummy" || it.accountKey == "superadmin"
        }
    }

    val activeCount = visibleAdmins.count { it.active }
    val linkedCount = visibleAdmins.count { it.linkedUid.isNotBlank() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_management_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sole Super Admin Spotlight Header
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = ForestDeep),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(ForestDeep, Color(0xFF471A94), ForestPrimary)
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = RoyalGold.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.VerifiedUser,
                                    contentDescription = null,
                                    tint = RoyalGold,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Super Admin: biswo.py",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                                AdminRoleBadge(AdminRole.SUPER_ADMIN)
                            }
                            Text(
                                "Only 1 Super Admin (biswo.py) exists in the system. All other team members are standard Admins.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SageSoft.copy(alpha = 0.92f)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GovernanceStatChip("Total Team", visibleAdmins.size.toString(), Modifier.weight(1f))
                        GovernanceStatChip("Active", activeCount.toString(), Modifier.weight(1f))
                        GovernanceStatChip("Linked", linkedCount.toString(), Modifier.weight(1f))
                    }
                }
            }
        }

        if (!canManageUsers) {
            item {
                Surface(
                    color = HarvestAmberContainer,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HarvestAmber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = HarvestAmber, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Only the Main Super User (Biswo) can add or remove users and super users.",
                            style = MaterialTheme.typography.bodySmall,
                            color = HarvestAmber,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canManageUsers) {
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForestPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_admin_button")
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add User / Admin")
                    }
                }
                OutlinedButton(
                    onClick = { showChangePasswordDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("change_password_button")
                ) {
                    Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change Password")
                }
            }
        }

        if (superAdminAccounts.isNotEmpty()) {
            item {
                Text(
                    text = "Sole Super Admin",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(superAdminAccounts, key = { "super_${it.accountKey.ifBlank { it.id }}" }) { account ->
                AdminAccountCard(
                    account = account,
                    currentAdmin = currentAdmin,
                    canManageUsers = canManageUsers,
                    onToggleActive = onToggleActive,
                    onRequestConfigure = { configuringAdmin = account },
                    onRequestDelete = { deletingAdmin = account }
                )
            }
        }

        item {
            Text(
                text = "Admins Under biswo.py (${standardAdminAccounts.size})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .testTag("admins_under_biswo_header")
            )
        }

        if (standardAdminAccounts.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No team admins added yet. Admins created by biswo.py appear here for activation, email binding, and credential setup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(standardAdminAccounts, key = { "admin_${it.accountKey.ifBlank { it.id }}" }) { account ->
                AdminAccountCard(
                    account = account,
                    currentAdmin = currentAdmin,
                    canManageUsers = canManageUsers,
                    onToggleActive = onToggleActive,
                    onRequestConfigure = { configuringAdmin = account },
                    onRequestDelete = { deletingAdmin = account }
                )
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

    configuringAdmin?.let { target ->
        ConfigureAdminDialog(
            target = target,
            onDismiss = { configuringAdmin = null },
            onSave = { display, email, newPassword ->
                onConfigureAdmin(target, display, email, newPassword)
                configuringAdmin = null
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
private fun GovernanceStatChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = SageSoft.copy(alpha = 0.88f)
            )
        }
    }
}

@Composable
private fun AdminAccountCard(
    account: AdminAccount,
    currentAdmin: AdminSession,
    canManageUsers: Boolean,
    onToggleActive: (AdminAccount, Boolean) -> Unit,
    onRequestConfigure: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val key = account.accountKey.ifBlank { account.id }
    val isMasterTarget = PicnicFinancialMath.isMasterSuperAdmin(
        account.email,
        account.username,
        key
    )
    val isSelf = key == currentAdmin.accountKey ||
        (isMasterTarget && PicnicFinancialMath.isMasterSuperAdmin(currentAdmin.email, currentAdmin.username, currentAdmin.accountKey))
    val effectiveDisplayName = if (isMasterTarget) "biswo.py" else account.displayName.ifBlank { account.username }
    val effectiveUsername = if (isMasterTarget) "biswo.py" else account.username
    val effectiveRole = if (isMasterTarget || account.accountKey == "super_dummy" || account.accountKey == "superadmin") {
        AdminRole.SUPER_ADMIN
    } else {
        AdminRole.ADMIN
    }
    val initials = effectiveDisplayName.trim().take(2).uppercase().ifBlank { "AD" }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (effectiveRole == AdminRole.SUPER_ADMIN) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (effectiveRole == AdminRole.SUPER_ADMIN) 1.25.dp else 1.dp,
            color = if (effectiveRole == AdminRole.SUPER_ADMIN) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_card_$key")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            if (effectiveRole == AdminRole.SUPER_ADMIN) ForestDeep else MaterialTheme.colorScheme.primaryContainer
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (effectiveRole == AdminRole.SUPER_ADMIN) RoyalGold else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${effectiveDisplayName}${if (isSelf) " (You)" else ""}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "@${effectiveUsername}${if (account.email.isNotBlank()) " • ${account.email}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (effectiveRole != AdminRole.SUPER_ADMIN) {
                        Text(
                            text = "Under Super Admin biswo.py",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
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

                if (canManageUsers && !isSelf && !isMasterTarget) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(
                            checked = account.active,
                            onCheckedChange = { onToggleActive(account, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ForestPrimary
                            ),
                            modifier = Modifier.testTag("toggle_active_${key}")
                        )
                        IconButton(
                            onClick = onRequestConfigure,
                            modifier = Modifier.testTag("configure_admin_${key}")
                        ) {
                            Icon(
                                Icons.Rounded.Edit,
                                contentDescription = "Configure admin",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onRequestDelete,
                            modifier = Modifier.testTag("delete_admin_${key}")
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete admin", tint = adaptiveCrimsonColor())
                        }
                    }
                }
            }
        }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = ForestPrimary) },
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
                Surface(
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
                            Text("Assigned Role: Admin", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text("Only biswo.py is Super Admin. New accounts receive standard Admin privileges.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val cleanEmail = email.trim()
            val emailValid = cleanEmail.isEmpty() || (cleanEmail.contains("@") && cleanEmail.substringAfter("@").contains("."))
            Button(
                onClick = { onCreate(username, displayName, email, AdminRole.ADMIN, password) },
                enabled = username.trim().length >= 3 && displayName.trim().isNotEmpty() && password.length >= 6 && emailValid,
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
private fun ConfigureAdminDialog(
    target: AdminAccount,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit
) {
    var displayName by remember(target.accountKey) { mutableStateOf(target.displayName) }
    var email by remember(target.accountKey) { mutableStateOf(target.email) }
    var newPassword by remember(target.accountKey) { mutableStateOf("") }

    val cleanEmail = email.trim()
    val emailValid = cleanEmail.isEmpty() || (cleanEmail.contains("@") && cleanEmail.substringAfter("@").contains("."))
    val passwordValid = newPassword.isEmpty() || newPassword.length >= 6
    val canSave = displayName.trim().isNotEmpty() && emailValid && passwordValid

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = ForestPrimary) },
        title = { Text("Configure @${target.username}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Manage this admin's profile, optional Google email lock, or reset their password under biswo.py.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_admin_display_name")
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google Email (optional lock)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_admin_email")
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("Reset Password (leave blank to keep)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_admin_password")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(displayName, email, newPassword.takeIf { it.isNotBlank() }) },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_configure_admin")
            ) {
                Text("Save Config")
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
        icon = { Icon(Icons.Rounded.LockReset, contentDescription = null, tint = ForestPrimary) },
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
