package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.AdminPermission
import com.example.ui.components.AdminRoleBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.PaymentReceiptDialog
import com.example.ui.components.SakuraRainOverlay
import com.example.ui.screens.ActivityLogsScreen
import com.example.ui.screens.AdminManagementScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.MigrationReportDialog
import com.example.ui.screens.NavigationMapScreen
import com.example.ui.screens.OneTimeTempPasswordDialog
import com.example.ui.screens.ParticipantsScreen
import com.example.ui.screens.PaymentsScreen
import com.example.ui.screens.PicnicPlansScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppTheme
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.LocalAppThemePalette
import com.example.ui.theme.SageSoft
import com.example.ui.viewmodel.PicnicViewModel
import com.example.ui.viewmodel.UiState
import com.example.ui.viewmodel.WorkspaceDataState
import kotlinx.coroutines.launch

const val ROUTE_DASHBOARD = "dashboard"
const val ROUTE_PARTICIPANTS = "participants"
const val ROUTE_PAYMENTS = "payments"
const val ROUTE_PICNIC_PLANS = "picnic_plans"
const val ROUTE_NAVIGATION_MAP = "navigation_map"
const val ROUTE_EXPENSES = "expenses"
const val ROUTE_REPORTS = "reports"
const val ROUTE_ADMIN_MANAGEMENT = "admin_management"
const val ROUTE_ACTIVITY_LOGS = "activity_logs"
const val ROUTE_SETTINGS = "settings"

private data class NavDestinationItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val AllDestinations = listOf(
    NavDestinationItem(ROUTE_DASHBOARD, "Dashboard", Icons.Rounded.Dashboard),
    NavDestinationItem(ROUTE_PARTICIPANTS, "Participants", Icons.Rounded.Groups),
    NavDestinationItem(ROUTE_PAYMENTS, "Payments", Icons.Rounded.Payments),
    NavDestinationItem(ROUTE_PICNIC_PLANS, "Picnic Plans", Icons.Rounded.Event),
    NavDestinationItem(ROUTE_NAVIGATION_MAP, "Route Map", Icons.Rounded.Navigation),
    NavDestinationItem(ROUTE_EXPENSES, "Expenses", Icons.Rounded.Receipt),
    NavDestinationItem(ROUTE_REPORTS, "Reports", Icons.Rounded.Assessment),
    NavDestinationItem(ROUTE_ADMIN_MANAGEMENT, "Admin Management", Icons.Rounded.AdminPanelSettings),
    NavDestinationItem(ROUTE_ACTIVITY_LOGS, "Activity Logs", Icons.Rounded.History),
    NavDestinationItem(ROUTE_SETTINGS, "Settings", Icons.Rounded.Settings)
)

private val BottomBarDestinations = listOf(
    NavDestinationItem(ROUTE_DASHBOARD, "Home", Icons.Rounded.Dashboard),
    NavDestinationItem(ROUTE_PICNIC_PLANS, "Picnics", Icons.Rounded.Event),
    NavDestinationItem(ROUTE_PARTICIPANTS, "People", Icons.Rounded.Groups),
    NavDestinationItem(ROUTE_PAYMENTS, "Payments", Icons.Rounded.Payments),
    NavDestinationItem(ROUTE_EXPENSES, "Expenses", Icons.Rounded.Receipt)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PicnicWorkspaceScaffold(
    viewModel: PicnicViewModel,
    onSignOut: () -> Unit,
    onSessionRevoked: (String) -> Unit = {},
    isDarkTheme: Boolean = true,
    onToggleDarkTheme: (Boolean) -> Unit = {},
    selectedTheme: AppTheme = AppTheme.LAVENDER,
    onSelectTheme: (AppTheme) -> Unit = {},
    isPetalRainEnabled: Boolean = true,
    onTogglePetalRain: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.workspaceState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val isRefreshingAdmins by viewModel.isRefreshingAdmins.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val latestReceipt by viewModel.latestReceipt.collectAsStateWithLifecycle()
    val generatedTempPassword by viewModel.generatedTempPassword.collectAsStateWithLifecycle()
    val migrationReport by viewModel.migrationReport.collectAsStateWithLifecycle()
    val revokedSessionReason by viewModel.revokedSessionReason.collectAsStateWithLifecycle()
    val trustedDeviceStatus by viewModel.trustedDeviceStatus.collectAsStateWithLifecycle()
    val themePalette = LocalAppThemePalette.current

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_DASHBOARD
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var pendingMapPlan by remember { mutableStateOf<com.example.data.model.PicnicPlan?>(null) }

    val visibleDestinations = remember(viewModel.currentAdmin) {
        val admin = viewModel.currentAdmin
        AllDestinations.filter { dest ->
            when (dest.route) {
                ROUTE_ADMIN_MANAGEMENT, ROUTE_SETTINGS -> admin.isMainSuperAdmin
                ROUTE_PICNIC_PLANS -> admin.hasPermission(AdminPermission.VIEW_PLANS) || admin.hasPermission(AdminPermission.MANAGE_PLANS)
                ROUTE_PARTICIPANTS -> admin.hasPermission(AdminPermission.VIEW_PARTICIPANTS) || admin.hasPermission(AdminPermission.MANAGE_PARTICIPANTS)
                ROUTE_PAYMENTS -> admin.hasPermission(AdminPermission.VIEW_PAYMENTS) || admin.hasPermission(AdminPermission.MANAGE_PAYMENTS)
                ROUTE_EXPENSES -> admin.hasPermission(AdminPermission.VIEW_EXPENSES) || admin.hasPermission(AdminPermission.MANAGE_EXPENSES)
                ROUTE_REPORTS -> admin.hasPermission(AdminPermission.VIEW_REPORTS)
                ROUTE_ACTIVITY_LOGS -> admin.hasPermission(AdminPermission.VIEW_ACTIVITY_LOGS)
                else -> true
            }
        }
    }
    val visibleBottomDestinations = remember(visibleDestinations) {
        val allowed = visibleDestinations.map { it.route }.toSet()
        BottomBarDestinations.filter { it.route in allowed }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    LaunchedEffect(revokedSessionReason) {
        revokedSessionReason?.let { reason ->
            onSessionRevoked(reason)
        }
    }

    LaunchedEffect(feedback) {
        feedback?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessages()
        }
    }

    LaunchedEffect(errorBanner) {
        errorBanner?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearMessages()
        }
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(ROUTE_DASHBOARD) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val currentTitle = AllDestinations.firstOrNull { it.route == currentRoute }?.label ?: "Dashboard"
    val workspaceName = (uiState as? UiState.Success)?.data?.settings?.workspaceName ?: "Picnic Planner"
    val currency = (uiState as? UiState.Success)?.data?.settings?.currencySymbol ?: "$"

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    color = themePalette.heroGradient.first(),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .background(Brush.linearGradient(themePalette.heroGradient))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Forest, contentDescription = null, tint = Color.White.copy(alpha = 0.9f))
                            Text(
                                text = workspaceName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${viewModel.currentAdmin.effectiveDisplayName} (@${viewModel.currentAdmin.effectiveUsername})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                        AdminRoleBadge(viewModel.currentAdmin.roleEnum)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                visibleDestinations.forEach { dest ->
                    NavigationDrawerItem(
                        label = { Text(dest.label, fontWeight = if (currentRoute == dest.route) FontWeight.SemiBold else FontWeight.Normal) },
                        selected = currentRoute == dest.route,
                        onClick = {
                            navigateTo(dest.route)
                            if (!isExpanded) scope.launch { drawerState.close() }
                        },
                        icon = { Icon(dest.icon, contentDescription = null) },
                        shape = RoundedCornerShape(14.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("nav_drawer_${dest.route}")
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                NavigationDrawerItem(
                    label = { Text("Logout", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium) },
                    selected = false,
                    onClick = {
                        if (!isExpanded) scope.launch { drawerState.close() }
                        showLogoutDialog = true
                    },
                    icon = {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("nav_drawer_logout")
                )
            }
        }

        val mainScaffold: @Composable () -> Unit = {
            val bgGradient = Brush.verticalGradient(
                colors = if (isDarkTheme) themePalette.darkBgGradient else themePalette.lightBgGradient
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgGradient)
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    themePalette.glowPrimary.copy(alpha = if (isDarkTheme) 0.28f else 0.12f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.86f, size.height * 0.08f),
                                radius = size.width * 0.72f
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    themePalette.glowSecondary.copy(alpha = if (isDarkTheme) 0.16f else 0.11f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.10f, size.height * 0.72f),
                                radius = size.width * 0.60f
                            )
                        )
                    }
            ) {
                if (isPetalRainEnabled) {
                    SakuraRainOverlay(alphaMultiplier = if (isDarkTheme) 0.55f else 0.42f)
                }
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    containerColor = Color.Transparent,
                topBar = {
                    TopAppBar(
                        title = {
                            Column {
                                Text(currentTitle, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "$workspaceName • @${viewModel.currentAdmin.effectiveUsername}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        navigationIcon = {
                            if (!isExpanded) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("menu_drawer_button")
                                ) {
                                    Icon(Icons.Rounded.Menu, contentDescription = "Open navigation menu")
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                        )
                    )
                },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            tonalElevation = 3.dp
                        ) {
                            visibleBottomDestinations.forEach { dest ->
                                NavigationBarItem(
                                    selected = currentRoute == dest.route,
                                    onClick = { navigateTo(dest.route) },
                                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                                    label = { Text(dest.label, maxLines = 1) },
                                    modifier = Modifier.testTag("bottom_nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isBusy) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .widthIn(max = 960.dp)
                                .fillMaxSize()
                        ) {
                            when (val state = uiState) {
                                is UiState.Loading -> {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                                            Text("Syncing picnic workspace...", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }

                                is UiState.Error -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                "Unable to load workspace",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            Text(state.message, style = MaterialTheme.typography.bodySmall)
                                            Button(onClick = onSignOut) {
                                                Text("Sign Out & Retry")
                                            }
                                        }
                                    }
                                }

                                is UiState.Success<WorkspaceDataState> -> {
                                    val data = state.data
                                    NavHost(
                                        navController = navController,
                                        startDestination = ROUTE_DASHBOARD
                                    ) {
                                        composable(ROUTE_DASHBOARD) {
                                            DashboardScreen(
                                                data = data,
                                                currentAdmin = viewModel.currentAdmin,
                                                onNavigatePlans = { navigateTo(ROUTE_PICNIC_PLANS) },
                                                onNavigateParticipants = { navigateTo(ROUTE_PARTICIPANTS) },
                                                onNavigatePayments = { navigateTo(ROUTE_PAYMENTS) },
                                                onNavigateExpenses = { navigateTo(ROUTE_EXPENSES) },
                                                onSeedSampleData = viewModel::seedSampleData
                                            )
                                        }
                                        composable(ROUTE_PARTICIPANTS) {
                                            ParticipantsScreen(
                                                data = data,
                                                onAddParticipant = viewModel::addParticipant,
                                                onBulkAdd = viewModel::bulkAddParticipants,
                                                onUpdateParticipant = viewModel::updateParticipant,
                                                onEnrollInPlan = viewModel::enrollInPlan,
                                                onUpdateRegistrationPayable = viewModel::updateRegistrationPayable,
                                                onSettlePayment = viewModel::settleParticipantPayment,
                                                onDeleteParticipant = viewModel::deleteOrArchiveParticipant
                                            )
                                        }
                                        composable(ROUTE_PAYMENTS) {
                                            PaymentsScreen(
                                                data = data,
                                                onRecordPayment = viewModel::recordPayment,
                                                onUpdatePayment = viewModel::updatePayment,
                                                onDeletePayment = viewModel::deletePayment,
                                                onViewReceipt = viewModel::showReceipt
                                            )
                                        }
                                        composable(ROUTE_PICNIC_PLANS) {
                                            PicnicPlansScreen(
                                                data = data,
                                                onSavePlan = viewModel::savePlan,
                                                onUpdateStatus = viewModel::updatePlanStatus,
                                                onDeleteOrArchivePlan = viewModel::deleteOrArchivePlan,
                                                onNavigateToPlan = { plan ->
                                                    pendingMapPlan = plan
                                                    navigateTo(ROUTE_NAVIGATION_MAP)
                                                }
                                            )
                                        }
                                        composable(ROUTE_NAVIGATION_MAP) {
                                            NavigationMapScreen(
                                                data = data,
                                                initialPlan = pendingMapPlan,
                                                onConsumeInitialPlan = { pendingMapPlan = null },
                                                onFeedback = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )
                                        }
                                        composable(ROUTE_EXPENSES) {
                                            ExpensesScreen(
                                                data = data,
                                                onSaveExpense = viewModel::saveExpense,
                                                onDeleteExpense = viewModel::deleteExpense
                                            )
                                        }
                                        composable(ROUTE_REPORTS) {
                                            ReportsScreen(
                                                data = data,
                                                onExportMessage = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )
                                        }
                                        composable(ROUTE_ADMIN_MANAGEMENT) {
                                            AdminManagementScreen(
                                                data = data,
                                                currentAdmin = viewModel.currentAdmin,
                                                onCreateAdmin = { u, d, e, r, p -> viewModel.createAdminAccount(u, d, e, r, p) },
                                                onConfigureAdmin = { t, d, e, np -> viewModel.configureAdminAccount(t, d, e, np) },
                                                onToggleActive = viewModel::toggleAdminActive,
                                                onDeleteAdmin = viewModel::deleteAdminAccount,
                                                onChangePassword = viewModel::changeOwnPassword,
                                                onCreateAdminWithDetails = viewModel::createAdminAccount,
                                                onConfigureAdminWithPhone = viewModel::configureAdminAccount,
                                                onConfigureAdminFull = viewModel::configureAdminAccountFull,
                                                onSetLifecycleStatus = viewModel::setAdminLifecycleStatus,
                                                onApprovePending = { viewModel.approvePendingAdmin(it) },
                                                onRejectPending = { viewModel.rejectPendingAdmin(it) },
                                                onResetPassword = viewModel::resetAdminPassword,
                                                onGenerateTempPassword = viewModel::generateTemporaryPassword,
                                                onUpdatePermissions = viewModel::updateAdminPermissions,
                                                onUnlockAccount = viewModel::unlockAdminAccount,
                                                onSoftDeleteAdmin = viewModel::softDeleteAdminAccount,
                                                onRunMigration = viewModel::runGovernanceMigration,
                                                isLoading = isBusy || isRefreshingAdmins,
                                                feedbackMessage = feedback,
                                                errorMessage = errorBanner,
                                                onDismissMessage = viewModel::clearMessages,
                                                onRefresh = { viewModel.refreshAdminAccounts(showFeedback = true) }
                                            )
                                        }
                                        composable(ROUTE_ACTIVITY_LOGS) {
                                            ActivityLogsScreen(data = data)
                                        }
                                        composable(ROUTE_SETTINGS) {
                                            SettingsScreen(
                                                data = data,
                                                currentAdmin = viewModel.currentAdmin,
                                                onUpdateSettings = viewModel::updateWorkspaceSettings,
                                                onSeedSampleData = viewModel::seedSampleData,
                                                onFeedback = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                },
                                                onRequestLogout = { showLogoutDialog = true },
                                                isDarkTheme = isDarkTheme,
                                                onToggleDarkTheme = onToggleDarkTheme,
                                                selectedTheme = selectedTheme,
                                                onSelectTheme = onSelectTheme,
                                                isPetalRainEnabled = isPetalRainEnabled,
                                                onTogglePetalRain = onTogglePetalRain,
                                                trustedDeviceStatus = trustedDeviceStatus,
                                                onTrustThisDevice = viewModel::trustCurrentDevice,
                                                onRevokeTrustedDevice = viewModel::revokeTrustedDevice
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        if (isExpanded) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(272.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        drawerContent()
                    }
                }
            ) {
                mainScaffold()
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(290.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) {
                        drawerContent()
                    }
                }
            ) {
                mainScaffold()
            }
        }
    }

    latestReceipt?.let { receipt ->
        PaymentReceiptDialog(
            payment = receipt,
            workspaceName = workspaceName,
            currency = currency,
            onDismiss = viewModel::dismissReceipt,
            onExportFeedback = { msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        )
    }

    generatedTempPassword?.let { tempResult ->
        OneTimeTempPasswordDialog(
            result = tempResult,
            onDismiss = viewModel::dismissTemporaryPassword
        )
    }

    migrationReport?.let { report ->
        MigrationReportDialog(
            report = report,
            onDismiss = viewModel::dismissMigrationReport
        )
    }

    if (showLogoutDialog) {
        ConfirmActionDialog(
            title = "Sign Out?",
            message = "Sign out of Picnic Planner as @${viewModel.currentAdmin.username}? You will need your admin credentials and shared authentication key to sign back in.",
            confirmLabel = "Sign Out",
            isDestructive = true,
            onConfirm = {
                showLogoutDialog = false
                onSignOut()
            },
            onDismiss = { showLogoutDialog = false }
        )
    }
}
