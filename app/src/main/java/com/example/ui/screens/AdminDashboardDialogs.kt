package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityLog
import com.example.data.model.AdminAccount
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.TemporaryPasswordResult
import com.example.data.remote.AdminGovernanceMigration
import com.example.data.security.PasswordHasher
import com.example.ui.components.StatusPill
import com.example.ui.theme.ForestPrimary
import com.example.util.InviteLinkHelper
import com.example.util.InviteMode
import com.example.util.QrCodeGenerator
import com.example.ui.theme.HarvestAmber
import com.example.ui.theme.HarvestAmberContainer
import com.example.ui.theme.MeadowEmerald
import com.example.ui.theme.MeadowEmeraldContainer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CreateAdminDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, AdminRole, String, String, List<String>) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var selectedPermissions by remember { mutableStateOf(AdminPermission.DEFAULT_STANDARD_KEYS.toSet()) }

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
                    isError = username.isNotEmpty() && username.trim().length < 3,
                    supportingText = if (username.isNotEmpty() && username.trim().length < 3) {
                        { Text("Username must be at least 3 characters") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_admin_username")
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_admin_display_name")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_admin_phone")
                )
                val emailTrim = email.trim()
                val isEmailMalformed = emailTrim.isNotEmpty() && (!emailTrim.contains("@") || !emailTrim.substringAfter("@").contains("."))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Google Email (optional lock)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    isError = isEmailMalformed,
                    supportingText = if (isEmailMalformed) {
                        { Text("Enter a valid Google email or leave blank") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_admin_email")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Initial Password (6+ chars) *") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = password.isNotEmpty() && password.length < 6,
                    supportingText = if (password.isNotEmpty() && password.length < 6) {
                        { Text("Password must be at least 6 characters") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_admin_password")
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                Text(
                    "Assigned Feature Permissions (${selectedPermissions.size}/${AdminPermission.entries.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                AdminPermission.entries.forEach { perm ->
                    val checked = perm.key in selectedPermissions
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                selectedPermissions = if (checked) {
                                    selectedPermissions - perm.key
                                } else {
                                    selectedPermissions + perm.key
                                }
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selectedPermissions = if (isChecked) {
                                    selectedPermissions + perm.key
                                } else {
                                    selectedPermissions - perm.key
                                }
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(perm.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(perm.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            val cleanEmail = email.trim()
            val emailValid = cleanEmail.isEmpty() || (cleanEmail.contains("@") && cleanEmail.substringAfter("@").contains("."))
            Button(
                onClick = {
                    onCreate(
                        username,
                        displayName,
                        email,
                        AdminRole.ADMIN,
                        password,
                        phone,
                        selectedPermissions.toList()
                    )
                },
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
fun ConfigureAdminDialog(
    target: AdminAccount,
    onDismiss: () -> Unit,
    onSave: (String, String, String?, String) -> Unit
) {
    var displayName by remember(target.accountKey) { mutableStateOf(target.displayName) }
    var phone by remember(target.accountKey) { mutableStateOf(target.phone) }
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
                    "Manage this admin's profile, phone, optional Google email lock, or reset their password under biswo.py.",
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
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone Number") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_admin_phone")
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
                onClick = { onSave(displayName, email, newPassword.takeIf { it.isNotBlank() }, phone) },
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
fun ResetAdminPasswordDialog(
    target: AdminAccount,
    onDismiss: () -> Unit,
    onConfirmReset: (newPassword: String, superAdminPassword: String) -> Unit
) {
    var newPassword by remember(target.accountKey) { mutableStateOf("") }
    var confirmPassword by remember(target.accountKey) { mutableStateOf("") }
    var superAdminPassword by remember(target.accountKey) { mutableStateOf("") }
    val strengthError = remember(newPassword) {
        if (newPassword.isEmpty()) null else PasswordHasher.validateStrongPassword(newPassword)
    }
    val matches = newPassword == confirmPassword
    val valid = strengthError == null && newPassword.isNotBlank() && matches && superAdminPassword.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.LockReset, contentDescription = null, tint = ForestPrimary) },
        title = { Text("Reset Password for @${target.username}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Sets a new Argon2id password and immediately invalidates all active sessions for @${target.username}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = { Text("New Strong Password (8+ chars, A-z & 0-9)") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = strengthError != null,
                    supportingText = if (strengthError != null) {
                        { Text(strengthError) }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reset_admin_new_password")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirm New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = confirmPassword.isNotEmpty() && !matches,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reset_admin_confirm_password")
                )
                OutlinedTextField(
                    value = superAdminPassword,
                    onValueChange = { superAdminPassword = it },
                    label = { Text("Re-enter biswo.py Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("super_admin_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReset(newPassword, superAdminPassword) },
                enabled = valid,
                modifier = Modifier.testTag("confirm_reset_password_button")
            ) {
                Text("Reset & Revoke Sessions")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun GenerateTempPasswordConfirmDialog(
    target: AdminAccount,
    onDismiss: () -> Unit,
    onConfirmGenerate: (superAdminPassword: String) -> Unit
) {
    var superAdminPassword by remember(target.accountKey) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = ForestPrimary) },
        title = { Text("Generate Temporary Password?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Generates a 16-character cryptographic one-time password valid for 24 hours, forces @${target.username} to change it on next login, and revokes active sessions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = superAdminPassword,
                    onValueChange = { superAdminPassword = it },
                    label = { Text("Re-enter biswo.py Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("super_admin_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmGenerate(superAdminPassword) },
                enabled = superAdminPassword.isNotBlank(),
                modifier = Modifier.testTag("confirm_generate_temp_password_button")
            ) {
                Text("Generate One-Time Password")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun OneTimeTempPasswordDialog(
    result: TemporaryPasswordResult,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(result.temporaryPassword) { mutableStateOf(false) }
    val expiryText = remember(result.expiresAtMillis) {
        SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.US).format(Date(result.expiresAtMillis))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Key, contentDescription = null, tint = HarvestAmber) },
        title = { Text("One-Time Temporary Password") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    color = HarvestAmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HarvestAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Copy this password now for @${result.username}. Only its Argon2id hash is stored — it can NEVER be viewed again after closing this window.",
                        style = MaterialTheme.typography.bodySmall,
                        color = HarvestAmber,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("one_time_temp_password_dialog")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Temporary Password", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = result.temporaryPassword,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Expires: $expiryText (24h) • Must change on next login",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(result.temporaryPassword))
                        copied = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("copy_temp_password_button")
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (copied) "Copied to Clipboard" else "Copy Temporary Password")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_temp_password_dialog")
            ) {
                Text("Done & Hide")
            }
        }
    )
}

@Composable
fun EditPermissionsDialog(
    target: AdminAccount,
    onDismiss: () -> Unit,
    onSavePermissions: (permissions: List<String>, superAdminPassword: String) -> Unit
) {
    var selected by remember(target.accountKey) { mutableStateOf(target.effectivePermissions.toSet()) }
    var superAdminPassword by remember(target.accountKey) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = ForestPrimary) },
        title = { Text("Permissions for @${target.username}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { selected = AdminPermission.DEFAULT_STANDARD_KEYS.toSet() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Full Access", maxLines = 1) }
                    OutlinedButton(
                        onClick = { selected = AdminPermission.READ_ONLY_KEYS.toSet() },
                        modifier = Modifier.weight(1f)
                    ) { Text("Read-Only", maxLines = 1) }
                }
                AdminPermission.entries.forEach { perm ->
                    val isChecked = perm.key in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                selected = if (isChecked) selected - perm.key else selected + perm.key
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + perm.key else selected - perm.key
                            },
                            modifier = Modifier.testTag("perm_checkbox_${perm.key}")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(perm.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                            Text(perm.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                OutlinedTextField(
                    value = superAdminPassword,
                    onValueChange = { superAdminPassword = it },
                    label = { Text("Re-enter biswo.py Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("super_admin_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSavePermissions(selected.toList(), superAdminPassword) },
                enabled = superAdminPassword.isNotBlank(),
                modifier = Modifier.testTag("confirm_save_permissions_button")
            ) {
                Text("Save Permissions")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun SuperAdminSoftDeleteDialog(
    target: AdminAccount,
    onDismiss: () -> Unit,
    onConfirmDelete: (superAdminPassword: String) -> Unit
) {
    var superAdminPassword by remember(target.accountKey) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
        title = { Text("Delete Admin '${target.username}'?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Soft-deletes '@${target.username}', revokes active sessions immediately, and preserves all audit logs, participants, payments, and expenses created by this admin.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = superAdminPassword,
                    onValueChange = { superAdminPassword = it },
                    label = { Text("Re-enter biswo.py Password *") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("super_admin_confirm_password_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDelete(superAdminPassword) },
                enabled = superAdminPassword.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_dialog_button")
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delete Admin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("cancel_dialog_button")) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun ChangePasswordDialog(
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
                    modifier = Modifier.fillMaxWidth().testTag("change_password_current")
                )
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("New Password (6+ chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = newPass.isNotEmpty() && newPass.length < 6,
                    supportingText = if (newPass.isNotEmpty() && newPass.length < 6) {
                        { Text("Minimum 6 characters required") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("change_password_new")
                )
                OutlinedTextField(
                    value = confirmPass,
                    onValueChange = { confirmPass = it },
                    label = { Text("Confirm New Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    isError = confirmPass.isNotEmpty() && confirmPass != newPass,
                    supportingText = if (confirmPass.isNotEmpty() && confirmPass != newPass) {
                        { Text("Passwords do not match") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("change_password_confirm")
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

@Composable
fun AdminActivityLogDialog(
    target: AdminAccount,
    logs: List<ActivityLog>,
    onDismiss: () -> Unit
) {
    val targetKey = target.accountKey.ifBlank { target.id }
    val matchingLogs = remember(logs, targetKey, target.username, target.linkedUid) {
        logs.filter { log ->
            log.targetAccountKey.equals(targetKey, ignoreCase = true) ||
                log.entityId.equals(targetKey, ignoreCase = true) ||
                log.adminUsername.equals(target.username, ignoreCase = true) ||
                log.actorUsername.equals(target.username, ignoreCase = true) ||
                (target.linkedUid.isNotBlank() && log.adminUid == target.linkedUid)
        }
    }
    val formatter = remember { SimpleDateFormat("MMM dd • HH:mm", Locale.US) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.History, contentDescription = null, tint = ForestPrimary) },
        title = { Text("Activity Log: @${target.username}") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (matchingLogs.isEmpty()) {
                    Text(
                        "No activity records logged yet for @${target.username}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    matchingLogs.take(40).forEach { log ->
                        val dateText = log.createdAt?.toDate()?.let { formatter.format(it) } ?: "Recent"
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(
                                        label = log.actionType.replace("_", " "),
                                        bg = MeadowEmeraldContainer,
                                        fg = MeadowEmerald
                                    )
                                    Text(dateText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(log.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                if (log.oldValues.isNotBlank() || log.newValues.isNotBlank()) {
                                    Text(
                                        text = "${log.oldValues.ifBlank { "-" }} -> ${log.newValues.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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
fun MigrationReportDialog(
    report: AdminGovernanceMigration.MigrationReport,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Security, contentDescription = null, tint = ForestPrimary) },
        title = { Text("Governance Migration Complete") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Additive idempotent backfill succeeded with zero data loss or balance modification:",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "• Accounts inspected: ${report.inspectedAccounts}\n" +
                        "• Accounts backfilled: ${report.migratedAccounts}\n" +
                        "• Active sessions backfilled: ${report.migratedSessions}\n" +
                        "• Already up-to-date: ${report.alreadyUpToDate}\n" +
                        "• Pre-migration snapshot ID: ${report.backupLogId}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                HorizontalDivider()
                Text(
                    text = AdminGovernanceMigration.ROLLBACK_INSTRUCTIONS,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("OK") }
        }
    )
}

@Composable
fun ShareInviteDialog(
    workspaceName: String,
    targetAdmin: AdminAccount? = null,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val initialUsername = targetAdmin?.username.orEmpty()
    val initialMode = if (initialUsername.isNotBlank()) InviteMode.SIGN_IN else InviteMode.REQUEST_ACCESS

    var baseUrl by remember { mutableStateOf("") }
    var inviteUsername by remember(targetAdmin?.accountKey) { mutableStateOf(initialUsername) }
    var inviteMode by remember(targetAdmin?.accountKey) { mutableStateOf(initialMode) }
    var qrShowsDeepLink by remember { mutableStateOf(true) }
    var copiedTag by remember { mutableStateOf("") }

    val hasHost = remember(baseUrl) { InviteLinkHelper.isConfiguredHostingUrl(baseUrl) }
    val inviteWebUrl = remember(baseUrl, workspaceName, inviteUsername, inviteMode) {
        InviteLinkHelper.buildInviteWebUrl(
            baseUrl = baseUrl,
            workspaceName = workspaceName,
            username = inviteUsername,
            mode = inviteMode
        )
    }
    val apkUrl = remember(baseUrl) { InviteLinkHelper.buildDirectApkUrl(baseUrl) }
    val deepLinkUrl = remember(workspaceName, inviteUsername, inviteMode) {
        InviteLinkHelper.buildDeepLinkUri(
            workspaceName = workspaceName,
            username = inviteUsername,
            mode = inviteMode
        )
    }
    val qrPayload = remember(qrShowsDeepLink, deepLinkUrl, inviteWebUrl, hasHost) {
        if (qrShowsDeepLink || !hasHost) deepLinkUrl else inviteWebUrl
    }
    val qrMatrix = remember(qrPayload) { QrCodeGenerator.generate(qrPayload) }
    val fullMessage = remember(baseUrl, workspaceName, inviteUsername, inviteMode) {
        InviteLinkHelper.buildInviteShareMessage(
            baseUrl = baseUrl,
            workspaceName = workspaceName,
            username = inviteUsername,
            mode = inviteMode
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = ForestPrimary) },
        title = {
            Text(
                if (targetAdmin != null) "Invite @${targetAdmin.username}" else "Invite & APK Download Links"
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("share_invite_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Passwords and Shared Keys are never in URLs. Deep links & QR work offline; host public/ on GitHub Pages or a custom web server for web APK downloads.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                if (qrMatrix != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.padding(2.dp)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .size(164.dp)
                                        .padding(10.dp)
                                        .testTag("invite_qr_code")
                                ) {
                                    val n = qrMatrix.size
                                    val cellW = size.width / n
                                    val cellH = size.height / n
                                    for (r in 0 until n) {
                                        for (c in 0 until n) {
                                            if (qrMatrix.modules[r][c]) {
                                                drawRect(
                                                    color = Color(0xFF140D26),
                                                    topLeft = Offset(c * cellW, r * cellH),
                                                    size = Size(cellW + 0.4f, cellH + 0.4f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (qrShowsDeepLink || !hasHost) {
                                    Button(
                                        onClick = { qrShowsDeepLink = true },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) { Text("QR: Deep Link", maxLines = 1) }
                                    OutlinedButton(
                                        onClick = { if (hasHost) qrShowsDeepLink = false },
                                        enabled = hasHost,
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) { Text("QR: Web Page", maxLines = 1) }
                                } else {
                                    OutlinedButton(
                                        onClick = { qrShowsDeepLink = true },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) { Text("QR: Deep Link", maxLines = 1) }
                                    Button(
                                        onClick = { qrShowsDeepLink = false },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) { Text("QR: Web Page", maxLines = 1) }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Hosted Portal Base URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_base_url_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { baseUrl = InviteLinkHelper.DEFAULT_GITHUB_PAGES_TEMPLATE },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("GitHub Pages", maxLines = 1) }
                    OutlinedButton(
                        onClick = { baseUrl = ""; qrShowsDeepLink = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("App Link Only", maxLines = 1) }
                }

                OutlinedTextField(
                    value = inviteUsername,
                    onValueChange = { inviteUsername = it },
                    label = { Text("Pre-fill Username (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("invite_username_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (inviteMode == InviteMode.SIGN_IN) {
                        Button(
                            onClick = { inviteMode = InviteMode.SIGN_IN },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Sign-In", maxLines = 1) }
                        OutlinedButton(
                            onClick = { inviteMode = InviteMode.REQUEST_ACCESS },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Request Access", maxLines = 1) }
                    } else {
                        OutlinedButton(
                            onClick = { inviteMode = InviteMode.SIGN_IN },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Sign-In", maxLines = 1) }
                        Button(
                            onClick = { inviteMode = InviteMode.REQUEST_ACCESS },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) { Text("Request Access", maxLines = 1) }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Installed App Deep Link (Works Offline)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(deepLinkUrl, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(deepLinkUrl))
                                copiedTag = "deep"
                                onFeedback("Deep link copied!")
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("copy_deep_link_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedTag == "deep") "Copied App Deep Link" else "Copy Deep Link")
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Hosted Invite Web Link", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasHost) inviteWebUrl else "Set a GitHub Pages or custom web URL above",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(inviteWebUrl))
                                copiedTag = "invite"
                                onFeedback("Invite link copied!")
                            },
                            enabled = hasHost,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("copy_invite_link_button")
                        ) {
                            Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedTag == "invite") "Copied Invite Link" else "Copy Invite Link")
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Hosted Direct APK Link", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (hasHost) apkUrl else "Set a GitHub Pages or custom web URL above",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(apkUrl))
                                copiedTag = "apk"
                                onFeedback("Direct APK link copied!")
                            },
                            enabled = hasHost,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("copy_apk_link_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedTag == "apk") "Copied APK Link" else "Copy Direct APK Link")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Join $workspaceName on Picnic Planner")
                        putExtra(Intent.EXTRA_TEXT, fullMessage)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Picnic Planner Invite"))
                    onFeedback("Share sheet opened.")
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("share_invite_sheet_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share Invite")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Close") }
        }
    )
}
