package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.security.PasswordHasher
import com.example.ui.components.AdminRoleBadge
import com.example.ui.components.SearchInputBar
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
import com.example.ui.theme.SageSoft
import com.example.ui.theme.SkySlate
import com.example.ui.theme.SkySlateContainer
import com.example.ui.theme.adaptiveCrimsonColor
import com.example.ui.viewmodel.WorkspaceDataState
import java.text.SimpleDateFormat
import java.util.Locale

enum class AdminSortColumn(val label: String) {
    USERNAME("Username"),
    FULL_NAME("Full Name"),
    REGISTRATION_DATE("Registration"),
    STATUS("Status"),
    LAST_LOGIN("Last Login")
}

enum class AdminDateFilter(val label: String, val days: Int?) {
    ALL("All Dates", null),
    LAST_7_DAYS("Last 7d", 7),
    LAST_30_DAYS("Last 30d", 30)
}

@Composable
fun AdminManagementScreen(
    data: WorkspaceDataState,
    currentAdmin: AdminSession,
    onCreateAdmin: (String, String, String, AdminRole, String) -> Unit,
    onToggleActive: (AdminAccount, Boolean) -> Unit,
    onDeleteAdmin: (AdminAccount) -> Unit,
    onChangePassword: (String, String) -> Unit,
    onConfigureAdmin: (AdminAccount, String, String, String?) -> Unit = { _, _, _, _ -> },
    onCreateAdminWithDetails: ((String, String, String, AdminRole, String, String, List<String>) -> Unit)? = null,
    onConfigureAdminWithPhone: ((AdminAccount, String, String, String?, String) -> Unit)? = null,
    onSetLifecycleStatus: (AdminAccount, AdminAccountStatus) -> Unit = { acct, st ->
        onToggleActive(acct, st == AdminAccountStatus.ACTIVE)
    },
    onApprovePending: (AdminAccount) -> Unit = { onToggleActive(it, true) },
    onRejectPending: (AdminAccount) -> Unit = { onToggleActive(it, false) },
    onResetPassword: (AdminAccount, String, String) -> Unit = { _, _, _ -> },
    onGenerateTempPassword: (AdminAccount, String) -> Unit = { _, _ -> },
    onUpdatePermissions: (AdminAccount, List<String>, String) -> Unit = { _, _, _ -> },
    onUnlockAccount: (AdminAccount) -> Unit = {},
    onSoftDeleteAdmin: ((AdminAccount, String) -> Unit)? = null,
    onRunMigration: () -> Unit = {}
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var deletingAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var configuringAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var resettingAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var tempPassAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var permissionsAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var logsAdmin by remember { mutableStateOf<AdminAccount?>(null) }
    var sharingInviteTarget by remember { mutableStateOf<AdminAccount?>(null) }
    var showWorkspaceInviteDialog by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<AdminAccountStatus?>(null) }
    var permissionFilter by remember { mutableStateOf<String?>(null) }
    var dateFilter by remember { mutableStateOf(AdminDateFilter.ALL) }
    var showDeleted by remember { mutableStateOf(false) }
    var sortColumn by remember { mutableStateOf(AdminSortColumn.USERNAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showPermMenu by remember { mutableStateOf(false) }
    var currentPage by remember { mutableIntStateOf(0) }
    val pageSize = 6

    val canManageUsers = PicnicFinancialMath.canManageAdmins(currentAdmin, data.settings?.superAdminUid)

    val nonLegacyAdmins = remember(data.admins) {
        data.admins.filterNot { acct ->
            val key = acct.accountKey.ifBlank { acct.id }
            val slug = (acct.username + key + acct.displayName + acct.email)
                .lowercase().replace(Regex("[^a-z0-9]"), "")
            slug.contains("alokkumar") && !PicnicFinancialMath.isMasterSuperAdmin(acct.email, acct.username, key)
        }
    }
    val deletedAdmins = remember(nonLegacyAdmins) {
        nonLegacyAdmins.filter { acct ->
            val key = acct.accountKey.ifBlank { acct.id }
            acct.isSoftDeleted && !PicnicFinancialMath.isMasterSuperAdmin(acct.email, acct.username, key)
        }
    }
    val visibleAdmins = remember(nonLegacyAdmins, showDeleted) {
        nonLegacyAdmins.filterNot { acct -> acct.isSoftDeleted && !showDeleted }
    }
    val superAdminAccounts = remember(visibleAdmins) {
        visibleAdmins.filter {
            val key = it.accountKey.ifBlank { it.id }
            PicnicFinancialMath.isMasterSuperAdmin(it.email, it.username, key) ||
                key == "super_dummy" || key == "superadmin"
        }
    }
    val standardAdminAccounts = remember(visibleAdmins) {
        visibleAdmins.filterNot {
            val key = it.accountKey.ifBlank { it.id }
            PicnicFinancialMath.isMasterSuperAdmin(it.email, it.username, key) ||
                key == "super_dummy" || key == "superadmin"
        }
    }

    val filteredSortedAdmins = remember(
        standardAdminAccounts, searchQuery, statusFilter, permissionFilter, dateFilter, sortColumn, sortAscending
    ) {
        val now = System.currentTimeMillis()
        val cutoffMillis = dateFilter.days?.let { now - it * 24L * 60L * 60L * 1000L }
        val filtered = standardAdminAccounts.filter { acct ->
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                acct.username.contains(q, ignoreCase = true) ||
                acct.displayName.contains(q, ignoreCase = true) ||
                acct.phone.contains(q, ignoreCase = true) ||
                acct.email.contains(q, ignoreCase = true)
            val matchesStatus = statusFilter == null || acct.statusEnum == statusFilter
            val matchesPerm = permissionFilter == null || permissionFilter in acct.effectivePermissions
            val createdMs = acct.createdAt?.toDate()?.time
            val matchesDate = cutoffMillis == null || (createdMs != null && createdMs >= cutoffMillis)
            matchesQuery && matchesStatus && matchesPerm && matchesDate
        }
        val baseComp = when (sortColumn) {
            AdminSortColumn.USERNAME -> compareBy<AdminAccount> { it.username.lowercase() }
            AdminSortColumn.FULL_NAME -> compareBy { it.effectiveDisplayName.lowercase() }
            AdminSortColumn.REGISTRATION_DATE -> compareBy { it.createdAt?.toDate()?.time ?: 0L }
            AdminSortColumn.STATUS -> compareBy { it.statusEnum.name }
            AdminSortColumn.LAST_LOGIN -> compareBy { it.lastLoginAt?.toDate()?.time ?: 0L }
        }
        if (sortAscending) filtered.sortedWith(baseComp) else filtered.sortedWith(baseComp.reversed())
    }

    val totalPages = ((filteredSortedAdmins.size + pageSize - 1) / pageSize).coerceAtLeast(1)
    LaunchedEffect(filteredSortedAdmins.size, totalPages) {
        if (currentPage >= totalPages) currentPage = (totalPages - 1).coerceAtLeast(0)
    }
    val pagedAdmins = remember(filteredSortedAdmins, currentPage) {
        val from = (currentPage * pageSize).coerceAtMost(filteredSortedAdmins.size)
        val to = (from + pageSize).coerceAtMost(filteredSortedAdmins.size)
        filteredSortedAdmins.subList(from, to)
    }

    val activeCount = standardAdminAccounts.count { !it.isSoftDeleted && it.statusEnum == AdminAccountStatus.ACTIVE && it.active }
    val pendingCount = standardAdminAccounts.count { !it.isSoftDeleted && it.statusEnum == AdminAccountStatus.PENDING }
    val lockedCount = standardAdminAccounts.count { !it.isSoftDeleted && (it.isLockedNow || it.mustChangePassword) }
    val hasActiveFilters = searchQuery.isNotBlank() || statusFilter != null || permissionFilter != null || dateFilter != AdminDateFilter.ALL

    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("admin_management_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                        .background(Brush.linearGradient(listOf(ForestDeep, Color(0xFF471A94), ForestPrimary)))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = RoyalGold.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.45f)),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = RoyalGold, modifier = Modifier.size(26.dp))
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Super Admin: biswo.py", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                                AdminRoleBadge(AdminRole.SUPER_ADMIN)
                            }
                            Text(
                                "Master governance console. Only biswo.py controls accounts, passwords, and permissions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SageSoft.copy(alpha = 0.92f)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GovernanceStatChip("Normal Admins", standardAdminAccounts.size.toString(), Modifier.weight(1f))
                        GovernanceStatChip("Active", activeCount.toString(), Modifier.weight(1f))
                        GovernanceStatChip("Pending", pendingCount.toString(), Modifier.weight(1f))
                        GovernanceStatChip("Locked/Temp", lockedCount.toString(), Modifier.weight(1f))
                    }
                }
            }
        }

        if (!canManageUsers) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = BerryCrimsonContainer),
                    border = BorderStroke(1.dp, BerryCrimson.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().testTag("admin_dashboard_403_banner")
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = BerryCrimson)
                            Text("403 Forbidden — Master Super Admin Only", style = MaterialTheme.typography.titleSmall, color = BerryCrimson, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Access denied for @${currentAdmin.effectiveUsername}. Only Master Super Admin biswo.py can view or manage administrator accounts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = BerryCrimson
                        )
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = { showChangePasswordDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("change_password_button")
                ) {
                    Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change My Password")
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showCreateDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary, contentColor = Color.White),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("create_admin_button")
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add User / Admin")
                        }
                        OutlinedButton(
                            onClick = { showChangePasswordDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("change_password_button")
                        ) {
                            Icon(Icons.Rounded.LockReset, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Change Password")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRunMigration,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("run_migration_button")
                        ) {
                            Icon(Icons.Rounded.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Migrate & Backup", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showWorkspaceInviteDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("share_workspace_invite_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share Invite", maxLines = 1)
                        }
                    }
                }
            }

            if (superAdminAccounts.isNotEmpty()) {
                item {
                    Text(
                        text = "Sole Master Super Admin (Protected)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(superAdminAccounts, key = { "super_${it.accountKey.ifBlank { it.id }}" }) { account ->
                    AdminAccountCard(
                        account = account,
                        currentAdmin = currentAdmin,
                        canManageUsers = true,
                        onToggleActive = { _, _ -> },
                        onApprove = {},
                        onReject = {},
                        onSuspend = {},
                        onUnlock = {},
                        onRequestResetPassword = {},
                        onRequestTempPassword = {},
                        onRequestEditPermissions = {},
                        onRequestConfigure = {},
                        onRequestDelete = {},
                        onViewLogs = { logsAdmin = account },
                        onRequestShareInvite = {}
                    )
                }
            }

            item {
                Text(
                    text = "Admins Under biswo.py (${standardAdminAccounts.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp).testTag("admins_under_biswo_header")
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchInputBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it; currentPage = 0 },
                        placeholder = "Search username, full name, phone, email...",
                        testTag = "admin_search_input"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = statusFilter == null,
                            onClick = { statusFilter = null; currentPage = 0 },
                            label = { Text("All (${standardAdminAccounts.size})") },
                            modifier = Modifier.testTag("filter_status_all")
                        )
                        AdminAccountStatus.entries.forEach { st ->
                            val count = standardAdminAccounts.count { it.statusEnum == st }
                            FilterChip(
                                selected = statusFilter == st,
                                onClick = { statusFilter = if (statusFilter == st) null else st; currentPage = 0 },
                                label = { Text("${st.label} ($count)") },
                                modifier = Modifier.testTag("filter_status_${st.name.lowercase()}")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_sort_selector")
                            ) { Text("Sort: ${sortColumn.label}", maxLines = 1) }
                            DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                AdminSortColumn.entries.forEach { col ->
                                    DropdownMenuItem(
                                        text = { Text(col.label) },
                                        onClick = { sortColumn = col; showSortMenu = false; currentPage = 0 }
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { sortAscending = !sortAscending; currentPage = 0 },
                            modifier = Modifier.testTag("admin_sort_direction")
                        ) {
                            Icon(
                                if (sortAscending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                contentDescription = if (sortAscending) "Sort ascending" else "Sort descending"
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { showPermMenu = true },
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_perm_filter")
                            ) {
                                Text(AdminPermission.fromKey(permissionFilter)?.label ?: "All Perms", maxLines = 1)
                            }
                            DropdownMenu(expanded = showPermMenu, onDismissRequest = { showPermMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("All Permissions") },
                                    onClick = { permissionFilter = null; showPermMenu = false; currentPage = 0 }
                                )
                                AdminPermission.entries.forEach { perm ->
                                    DropdownMenuItem(
                                        text = { Text(perm.label) },
                                        onClick = { permissionFilter = perm.key; showPermMenu = false; currentPage = 0 }
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AdminDateFilter.entries.forEach { df ->
                            FilterChip(
                                selected = dateFilter == df,
                                onClick = { dateFilter = df; currentPage = 0 },
                                label = { Text(df.label) },
                                modifier = Modifier.testTag("filter_date_${df.name.lowercase()}")
                            )
                        }
                        if (deletedAdmins.isNotEmpty()) {
                            FilterChip(
                                selected = showDeleted,
                                onClick = { showDeleted = !showDeleted; currentPage = 0 },
                                label = { Text("Deleted (${deletedAdmins.size})") },
                                modifier = Modifier.testTag("filter_show_deleted")
                            )
                        }
                    }
                }
            }

            if (pagedAdmins.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("admin_empty_state")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (standardAdminAccounts.isEmpty()) {
                                    "No other admins yet. Tap 'Add User / Admin' to create one under biswo.py."
                                } else {
                                    "No normal admin accounts match the current filters."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasActiveFilters) {
                                TextButton(
                                    onClick = {
                                        searchQuery = ""
                                        statusFilter = null
                                        permissionFilter = null
                                        dateFilter = AdminDateFilter.ALL
                                        currentPage = 0
                                    },
                                    modifier = Modifier.height(48.dp).testTag("clear_admin_filters_button")
                                ) {
                                    Text("Clear Filters")
                                }
                            }
                        }
                    }
                }
            } else {
                items(pagedAdmins, key = { "admin_${it.accountKey.ifBlank { it.id }.ifBlank { it.username }}" }) { account ->
                    AdminAccountCard(
                        account = account,
                        currentAdmin = currentAdmin,
                        canManageUsers = true,
                        onToggleActive = onToggleActive,
                        onApprove = { onApprovePending(account) },
                        onReject = { onRejectPending(account) },
                        onSuspend = { onSetLifecycleStatus(account, AdminAccountStatus.SUSPENDED) },
                        onUnlock = { onUnlockAccount(account) },
                        onRequestResetPassword = { resettingAdmin = account },
                        onRequestTempPassword = { tempPassAdmin = account },
                        onRequestEditPermissions = { permissionsAdmin = account },
                        onRequestConfigure = { configuringAdmin = account },
                        onRequestDelete = { deletingAdmin = account },
                        onViewLogs = { logsAdmin = account },
                        onRequestShareInvite = { sharingInviteTarget = account }
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { if (currentPage > 0) currentPage-- },
                        enabled = currentPage > 0,
                        modifier = Modifier.height(48.dp).testTag("admin_page_prev")
                    ) { Text("Previous") }
                    Text(
                        text = "Page ${currentPage + 1} of $totalPages (${filteredSortedAdmins.size} accounts)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("admin_page_indicator")
                    )
                    OutlinedButton(
                        onClick = { if (currentPage + 1 < totalPages) currentPage++ },
                        enabled = currentPage + 1 < totalPages,
                        modifier = Modifier.height(48.dp).testTag("admin_page_next")
                    ) { Text("Next") }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showCreateDialog) {
        CreateAdminDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { user, display, email, role, pass, phone, perms ->
                val rich = onCreateAdminWithDetails
                if (rich != null) rich(user, display, email, role, pass, phone, perms)
                else onCreateAdmin(user, display, email, role, pass)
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
            onSave = { display, email, newPassword, phone ->
                val withPhone = onConfigureAdminWithPhone
                if (withPhone != null) withPhone(target, display, email, newPassword, phone)
                else onConfigureAdmin(target, display, email, newPassword)
                configuringAdmin = null
            }
        )
    }

    resettingAdmin?.let { target ->
        ResetAdminPasswordDialog(
            target = target,
            onDismiss = { resettingAdmin = null },
            onConfirmReset = { newPass, superPass ->
                onResetPassword(target, newPass, superPass)
                resettingAdmin = null
            }
        )
    }

    tempPassAdmin?.let { target ->
        GenerateTempPasswordConfirmDialog(
            target = target,
            onDismiss = { tempPassAdmin = null },
            onConfirmGenerate = { superPass ->
                onGenerateTempPassword(target, superPass)
                tempPassAdmin = null
            }
        )
    }

    permissionsAdmin?.let { target ->
        EditPermissionsDialog(
            target = target,
            onDismiss = { permissionsAdmin = null },
            onSavePermissions = { perms, superPass ->
                onUpdatePermissions(target, perms, superPass)
                permissionsAdmin = null
            }
        )
    }

    logsAdmin?.let { target ->
        AdminActivityLogDialog(
            target = target,
            logs = data.logs,
            onDismiss = { logsAdmin = null }
        )
    }

    deletingAdmin?.let { target ->
        SuperAdminSoftDeleteDialog(
            target = target,
            onDismiss = { deletingAdmin = null },
            onConfirmDelete = { superPass ->
                val softDel = onSoftDeleteAdmin
                if (softDel != null) softDel(target, superPass) else onDeleteAdmin(target)
                deletingAdmin = null
            }
        )
    }

    if (showWorkspaceInviteDialog || sharingInviteTarget != null) {
        ShareInviteDialog(
            workspaceName = data.settings?.workspaceName ?: "Picnic Planner",
            targetAdmin = sharingInviteTarget,
            onDismiss = {
                showWorkspaceInviteDialog = false
                sharingInviteTarget = null
            }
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
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = SageSoft.copy(alpha = 0.88f), maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminAccountCard(
    account: AdminAccount,
    currentAdmin: AdminSession,
    canManageUsers: Boolean,
    onToggleActive: (AdminAccount, Boolean) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onSuspend: () -> Unit,
    onUnlock: () -> Unit,
    onRequestResetPassword: () -> Unit,
    onRequestTempPassword: () -> Unit,
    onRequestEditPermissions: () -> Unit,
    onRequestConfigure: () -> Unit,
    onRequestDelete: () -> Unit,
    onViewLogs: () -> Unit,
    onRequestShareInvite: () -> Unit = {}
) {
    val key = account.accountKey.ifBlank { account.id }
    val isMasterTarget = PicnicFinancialMath.isMasterSuperAdmin(account.email, account.username, key)
    val isSelf = key == currentAdmin.accountKey || (isMasterTarget && currentAdmin.isMainSuperAdmin)
    val effectiveDisplayName = if (isMasterTarget) "biswo.py" else account.displayName.ifBlank { account.username }
    val effectiveUsername = if (isMasterTarget) "biswo.py" else account.username
    val effectiveRole = if (isMasterTarget) AdminRole.SUPER_ADMIN else AdminRole.ADMIN
    val statusEnum = account.statusEnum
    val dateFmt = remember { SimpleDateFormat("MMM dd, yyyy", Locale.US) }
    val dateTimeFmt = remember { SimpleDateFormat("MMM dd • HH:mm", Locale.US) }

    val (statusBg, statusFg) = when (statusEnum) {
        AdminAccountStatus.ACTIVE -> MeadowEmeraldContainer to MeadowEmerald
        AdminAccountStatus.PENDING -> HarvestAmberContainer to HarvestAmber
        AdminAccountStatus.INACTIVE -> BerryCrimsonContainer to BerryCrimson
        AdminAccountStatus.SUSPENDED -> HarvestAmberContainer to BerryCrimson
        AdminAccountStatus.REJECTED -> BerryCrimsonContainer to BerryCrimson
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (effectiveRole == AdminRole.SUPER_ADMIN) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth().testTag("admin_card_$key")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(
                        if (effectiveRole == AdminRole.SUPER_ADMIN) ForestDeep else MaterialTheme.colorScheme.primaryContainer
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = effectiveDisplayName.trim().take(2).uppercase().ifBlank { "AD" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (effectiveRole == AdminRole.SUPER_ADMIN) RoyalGold else MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${effectiveDisplayName}${if (isSelf) " (You)" else ""}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "@$effectiveUsername" +
                            (if (account.phone.isNotBlank()) " • ${account.phone}" else "") +
                            (if (account.email.isNotBlank()) " • ${account.email}" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Registered: ${account.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Legacy"}" +
                            if (!isMasterTarget) " • Under Super Admin biswo.py" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AdminRoleBadge(effectiveRole)
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(label = statusEnum.label, bg = statusBg, fg = statusFg)
                StatusPill(
                    label = if (account.linkedUid.isNotBlank()) "Linked" else "Pending Sign-In",
                    bg = SkySlateContainer,
                    fg = SkySlate
                )
                StatusPill(
                    label = if (account.isPasswordSet) "Password Set" else "No Password",
                    bg = MaterialTheme.colorScheme.surfaceVariant,
                    fg = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (account.isSoftDeleted) {
                    StatusPill(label = "Deleted", bg = BerryCrimsonContainer, fg = BerryCrimson)
                }
                if (account.mustChangePassword) {
                    StatusPill(label = "Must Change Password", bg = HarvestAmberContainer, fg = HarvestAmber)
                }
                if (account.isLockedNow) {
                    StatusPill(label = "Locked", bg = BerryCrimsonContainer, fg = BerryCrimson)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Password: ${PasswordHasher.MASKED_PASSWORD_DISPLAY}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = PasswordHasher.PASSWORD_HASHED_LABEL,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    val lastLoginText = account.lastLoginAt?.toDate()?.let { dateTimeFmt.format(it) } ?: "Never"
                    Text(
                        text = "Last Login: $lastLoginText",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (account.lastLoginClient.isNotBlank()) {
                        Text(account.lastLoginClient, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Text(
                text = "Permissions (${account.effectivePermissions.size}/${AdminPermission.entries.size}): " +
                    account.effectivePermissions.take(4).joinToString(", ") {
                        AdminPermission.fromKey(it)?.label ?: it
                    } + if (account.effectivePermissions.size > 4) " +${account.effectivePermissions.size - 4} more" else "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )

            if (canManageUsers && !isSelf && !isMasterTarget && !account.isSoftDeleted) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Switch(
                        checked = statusEnum == AdminAccountStatus.ACTIVE && account.active,
                        onCheckedChange = { onToggleActive(account, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ForestPrimary),
                        modifier = Modifier.testTag("toggle_active_$key")
                    )
                    IconButton(onClick = onRequestEditPermissions, modifier = Modifier.testTag("edit_permissions_$key")) {
                        Icon(Icons.Rounded.Security, contentDescription = "Edit permissions", tint = ForestPrimary)
                    }
                    IconButton(onClick = onRequestResetPassword, modifier = Modifier.testTag("reset_password_$key")) {
                        Icon(Icons.Rounded.LockReset, contentDescription = "Reset password", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onRequestTempPassword, modifier = Modifier.testTag("temp_password_$key")) {
                        Icon(Icons.Rounded.Key, contentDescription = "Generate temporary password", tint = HarvestAmber)
                    }
                    IconButton(onClick = onViewLogs, modifier = Modifier.testTag("activity_log_$key")) {
                        Icon(Icons.Rounded.History, contentDescription = "View activity log")
                    }
                    IconButton(onClick = onRequestConfigure, modifier = Modifier.testTag("configure_admin_$key")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Configure admin", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onRequestShareInvite, modifier = Modifier.testTag("invite_admin_$key")) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share invite link", tint = ForestPrimary)
                    }
                    IconButton(onClick = onRequestDelete, modifier = Modifier.testTag("delete_admin_$key")) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete admin", tint = adaptiveCrimsonColor())
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (statusEnum == AdminAccountStatus.PENDING) {
                        TextButton(onClick = onApprove, modifier = Modifier.height(48.dp).testTag("approve_admin_$key")) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MeadowEmerald, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Approve", color = MeadowEmerald)
                        }
                        TextButton(onClick = onReject, modifier = Modifier.height(48.dp).testTag("reject_admin_$key")) {
                            Icon(Icons.Rounded.Block, contentDescription = null, tint = BerryCrimson, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reject", color = BerryCrimson)
                        }
                    } else if (statusEnum != AdminAccountStatus.SUSPENDED) {
                        TextButton(onClick = onSuspend, modifier = Modifier.height(48.dp).testTag("suspend_admin_$key")) {
                            Icon(Icons.Rounded.PauseCircle, contentDescription = null, tint = HarvestAmber, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Suspend", color = HarvestAmber)
                        }
                    }
                    if (account.isLockedNow) {
                        TextButton(onClick = onUnlock, modifier = Modifier.height(48.dp).testTag("unlock_admin_$key")) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Unlock")
                        }
                    }
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onViewLogs, modifier = Modifier.height(48.dp).testTag("activity_log_$key")) {
                        Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("View Activity Log")
                    }
                }
            }
        }
    }
}
