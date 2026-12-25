package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ActivityLog
import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.DashboardSummary
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.Participant
import com.example.data.model.ParticipantSummary
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.example.data.model.PlanFinancialSummary
import com.example.data.model.SharedAuthSettings
import com.example.data.model.TemporaryPasswordResult
import com.example.data.remote.AdminAuthRepository
import com.example.data.remote.AdminGovernanceMigration
import com.example.data.remote.BulkParticipantEntry
import com.example.data.remote.PicnicRepository
import com.example.data.remote.SampleDataSeeder
import com.example.data.remote.SessionStatus
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.max

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class WorkspaceDataState(
    val settings: SharedAuthSettings? = null,
    val plans: List<PicnicPlan> = emptyList(),
    val participants: List<Participant> = emptyList(),
    val registrations: List<PicnicParticipant> = emptyList(),
    val payments: List<Payment> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val admins: List<AdminAccount> = emptyList(),
    val logs: List<ActivityLog> = emptyList(),
    val participantSummaries: List<ParticipantSummary> = emptyList(),
    val planSummaries: List<PlanFinancialSummary> = emptyList(),
    val dashboard: DashboardSummary = DashboardSummary()
)

class PicnicViewModel(
    private val db: FirebaseFirestore,
    private val picnicRepo: PicnicRepository,
    private val adminAuthRepo: AdminAuthRepository,
    val currentAdmin: AdminSession
) : ViewModel() {

    private val _busy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _refreshingAdmins = MutableStateFlow(false)
    val isRefreshingAdmins: StateFlow<Boolean> = _refreshingAdmins.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _latestReceipt = MutableStateFlow<Payment?>(null)
    val latestReceipt: StateFlow<Payment?> = _latestReceipt.asStateFlow()

    private val _generatedTempPassword = MutableStateFlow<TemporaryPasswordResult?>(null)
    val generatedTempPassword: StateFlow<TemporaryPasswordResult?> = _generatedTempPassword.asStateFlow()

    private val _migrationReport = MutableStateFlow<AdminGovernanceMigration.MigrationReport?>(null)
    val migrationReport: StateFlow<AdminGovernanceMigration.MigrationReport?> = _migrationReport.asStateFlow()

    private val _revokedSessionReason = MutableStateFlow<String?>(null)
    val revokedSessionReason: StateFlow<String?> = _revokedSessionReason.asStateFlow()

    private val _trustedDeviceStatus = MutableStateFlow<com.example.data.remote.TrustedDeviceStatus?>(null)
    val trustedDeviceStatus: StateFlow<com.example.data.remote.TrustedDeviceStatus?> = _trustedDeviceStatus.asStateFlow()

    init {
        if (!currentAdmin.isMainSuperAdmin && currentAdmin.uid.isNotBlank()) {
            viewModelScope.launch {
                adminAuthRepo.observeSessionStatus(currentAdmin.uid, currentAdmin.sessionVersion)
                    .collect { sessionStatus ->
                        if (sessionStatus is SessionStatus.Revoked) {
                            _revokedSessionReason.value = sessionStatus.reason
                        }
                    }
            }
        } else if (currentAdmin.isMainSuperAdmin) {
            refreshTrustedDeviceStatus()
            refreshAdminAccounts(showFeedback = false)
        }
    }

    private val coreStreams: Flow<CorePart> = combine(
        if (currentAdmin.hasPermission(AdminPermission.VIEW_PLANS) || currentAdmin.hasPermission(AdminPermission.MANAGE_PLANS)) {
            safeFlow(picnicRepo.observePicnicPlans())
        } else flowOf(emptyList()),
        if (currentAdmin.hasPermission(AdminPermission.VIEW_PARTICIPANTS) || currentAdmin.hasPermission(AdminPermission.MANAGE_PARTICIPANTS)) {
            safeFlow(picnicRepo.observeParticipants())
        } else flowOf(emptyList()),
        if (currentAdmin.hasPermission(AdminPermission.VIEW_PARTICIPANTS) ||
            currentAdmin.hasPermission(AdminPermission.MANAGE_PARTICIPANTS) ||
            currentAdmin.hasPermission(AdminPermission.VIEW_PAYMENTS) ||
            currentAdmin.hasPermission(AdminPermission.MANAGE_PAYMENTS)
        ) {
            safeFlow(picnicRepo.observeRegistrations())
        } else flowOf(emptyList()),
        if (currentAdmin.hasPermission(AdminPermission.VIEW_PAYMENTS) || currentAdmin.hasPermission(AdminPermission.MANAGE_PAYMENTS)) {
            safeFlow(picnicRepo.observePayments())
        } else flowOf(emptyList()),
        if (currentAdmin.hasPermission(AdminPermission.VIEW_EXPENSES) || currentAdmin.hasPermission(AdminPermission.MANAGE_EXPENSES)) {
            safeFlow(picnicRepo.observeExpenses())
        } else flowOf(emptyList())
    ) { plans, participants, registrations, payments, expenses ->
        CorePart(plans, participants, registrations, payments, expenses)
    }

    private val adminStreams: Flow<AdminPart> = combine(
        safeFlow(adminAuthRepo.observeSharedSettings()),
        if (currentAdmin.isMainSuperAdmin ||
            PicnicFinancialMath.isMasterSuperAdmin(
                currentAdmin.email,
                currentAdmin.username,
                currentAdmin.accountKey
            )
        ) {
            safeFlow(adminAuthRepo.observeAdminAccounts())
        } else flowOf(emptyList()),
        if (currentAdmin.hasPermission(AdminPermission.VIEW_ACTIVITY_LOGS)) {
            safeFlow(picnicRepo.observeActivityLogs())
        } else flowOf(emptyList())
    ) { settings, admins, logs ->
        AdminPart(settings, admins, logs)
    }

    val workspaceState: StateFlow<UiState<WorkspaceDataState>> = combine(coreStreams, adminStreams) { core, admin ->
        buildWorkspaceState(core, admin)
    }
        .map<WorkspaceDataState, UiState<WorkspaceDataState>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing workspace data", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load workspace data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun <T> safeFlow(flow: Flow<T>): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        throw (firestoreError ?: error)
    }

    private fun buildWorkspaceState(core: CorePart, admin: AdminPart): WorkspaceDataState =
        computeWorkspaceState(
            settings = admin.settings,
            plans = core.plans,
            participants = core.participants,
            registrations = core.registrations,
            payments = core.payments,
            expenses = core.expenses,
            admins = admin.admins,
            logs = admin.logs
        )

    fun clearMessages() {
        _feedback.value = null
        _errorBanner.value = null
    }

    fun dismissReceipt() {
        _latestReceipt.value = null
    }

    fun showReceipt(payment: Payment) {
        _latestReceipt.value = payment
    }

    fun dismissTemporaryPassword() {
        _generatedTempPassword.value = null
    }

    fun dismissMigrationReport() {
        _migrationReport.value = null
    }

    private fun runAction(successMessage: String? = null, block: suspend () -> Result<Any?>) {
        viewModelScope.launch {
            _busy.value = true
            _errorBanner.value = null
            val res = block()
            _busy.value = false
            res.onSuccess { value ->
                if (successMessage != null) _feedback.value = successMessage
                else if (value is String && value.isNotBlank()) _feedback.value = value
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Operation failed."
            }
        }
    }

    // --- PICNIC PLAN ACTIONS ---

    fun savePlan(plan: PicnicPlan) {
        val msg = if (plan.id.isBlank()) "Picnic plan created." else "Picnic plan updated."
        runAction(msg) { picnicRepo.savePicnicPlan(currentAdmin, plan) }
    }

    fun updatePlanStatus(plan: PicnicPlan, status: PicnicStatus) {
        runAction("Plan marked as ${status.label}.") {
            picnicRepo.updatePicnicPlanStatus(currentAdmin, plan, status)
        }
    }

    fun deleteOrArchivePlan(plan: PicnicPlan) {
        runAction { picnicRepo.deleteOrArchivePicnicPlan(currentAdmin, plan) }
    }

    // --- PARTICIPANT ACTIONS ---

    fun addParticipant(
        fullName: String,
        phone: String,
        address: String,
        registrationDate: String,
        notes: String,
        enrollPlan: PicnicPlan?,
        amountPayable: Double,
        attendanceStatus: com.example.data.model.AttendanceStatus,
        initialPaidAmount: Double,
        paymentMethod: com.example.data.model.PaymentMethod,
        paymentReference: String
    ) {
        runAction("Participant '$fullName' added.") {
            picnicRepo.addParticipant(
                admin = currentAdmin,
                fullName = fullName,
                phone = phone,
                address = address,
                registrationDate = registrationDate,
                notes = notes,
                enrollPlan = enrollPlan,
                amountPayable = amountPayable,
                attendanceStatus = attendanceStatus,
                initialPaidAmount = initialPaidAmount,
                paymentMethod = paymentMethod,
                paymentReference = paymentReference
            )
        }
    }

    fun bulkAddParticipants(
        entries: List<BulkParticipantEntry>,
        registrationDate: String,
        enrollPlan: PicnicPlan?,
        perPersonPayable: Double
    ) {
        runAction {
            picnicRepo.bulkAddParticipants(currentAdmin, entries, registrationDate, enrollPlan, perPersonPayable)
                .map { count -> "Added $count participants." }
        }
    }

    fun updateParticipant(participant: Participant) {
        runAction("Participant updated.") {
            picnicRepo.updateParticipant(currentAdmin, participant)
        }
    }

    fun enrollInPlan(participant: Participant, plan: PicnicPlan, payable: Double, notes: String = "") {
        runAction("Enrolled ${participant.fullName} in ${plan.name}.") {
            picnicRepo.enrollParticipantInPlan(currentAdmin, participant, plan, payable, notes)
        }
    }

    fun updateRegistrationPayable(registrationId: String, newPayable: Double) {
        runAction("Registration fee updated.") {
            picnicRepo.updateRegistrationPayable(currentAdmin, registrationId, newPayable)
        }
    }

    fun deleteOrArchiveParticipant(participant: Participant) {
        runAction { picnicRepo.deleteOrArchiveParticipant(currentAdmin, participant) }
    }

    // --- PAYMENT ACTIONS ---

    fun recordPayment(
        registration: PicnicParticipant,
        amount: Double,
        paymentDate: String,
        method: PaymentMethod,
        reference: String,
        description: String,
        overpaymentAuthorized: Boolean
    ) {
        viewModelScope.launch {
            _busy.value = true
            _errorBanner.value = null
            val res = picnicRepo.recordPayment(
                admin = currentAdmin,
                registration = registration,
                amount = amount,
                paymentDate = paymentDate,
                method = method,
                reference = reference,
                description = description,
                overpaymentAuthorized = overpaymentAuthorized
            )
            _busy.value = false
            res.onSuccess { payment ->
                _feedback.value = "Payment ${payment.transactionCode} recorded."
                _latestReceipt.value = payment
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to record payment."
            }
        }
    }

    fun settleParticipantPayment(
        registration: PicnicParticipant,
        settledAmount: Double
    ) {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        runAction("Payment confirmed for ${registration.participantName}. Added to gross.") {
            picnicRepo.recordPayment(
                admin = currentAdmin,
                registration = registration,
                amount = settledAmount,
                paymentDate = today,
                method = PaymentMethod.CASH,
                reference = "",
                description = "Confirmed & settled from People",
                overpaymentAuthorized = false
            )
        }
    }

    fun updatePayment(
        existing: Payment,
        newAmount: Double,
        newDate: String,
        newMethod: PaymentMethod,
        newReference: String,
        newDescription: String,
        overpaymentAuthorized: Boolean
    ) {
        runAction("Payment updated & balance recalculated.") {
            picnicRepo.updatePayment(
                admin = currentAdmin,
                existingPayment = existing,
                newAmount = newAmount,
                newDate = newDate,
                newMethod = newMethod,
                newReference = newReference,
                newDescription = newDescription,
                overpaymentAuthorized = overpaymentAuthorized
            )
        }
    }

    fun deletePayment(payment: Payment) {
        runAction("Payment deleted & balance recalculated.") {
            picnicRepo.deletePayment(currentAdmin, payment)
        }
    }

    // --- EXPENSE ACTIONS ---

    fun saveExpense(expense: Expense) {
        val msg = if (expense.id.isBlank()) "Expense recorded." else "Expense updated."
        runAction(msg) { picnicRepo.saveExpense(currentAdmin, expense) }
    }

    fun deleteExpense(expense: Expense) {
        runAction("Expense deleted.") { picnicRepo.deleteExpense(currentAdmin, expense) }
    }

    // --- ADMIN & SETTINGS ACTIONS ---

    fun createAdminAccount(
        username: String,
        displayName: String,
        email: String,
        role: AdminRole,
        initialPassword: String,
        phone: String = "",
        permissions: List<String> = AdminPermission.DEFAULT_STANDARD_KEYS
    ) {
        runAction("Admin account '$username' created under biswo.py.") {
            adminAuthRepo.createAdminAccount(
                currentAdmin = currentAdmin,
                username = username,
                displayName = displayName,
                email = email,
                role = role,
                initialPassword = initialPassword,
                phone = phone,
                permissions = permissions
            )
        }
    }

    fun refreshAdminAccounts(showFeedback: Boolean = false) {
        if (!currentAdmin.isMainSuperAdmin) return
        viewModelScope.launch {
            _refreshingAdmins.value = true
            val res = adminAuthRepo.refreshAdminAccounts()
            _refreshingAdmins.value = false
            res.onSuccess { list ->
                if (showFeedback) {
                    _feedback.value = "Synced ${list.size} admin record(s) from database."
                }
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to refresh admin accounts."
            }
        }
    }

    fun configureAdminAccount(
        target: AdminAccount,
        displayName: String,
        email: String,
        newPassword: String?,
        phone: String = target.phone
    ) {
        runAction("Updated configuration for '${target.username}'.") {
            adminAuthRepo.updateAdminConfiguration(currentAdmin, target, displayName, email, newPassword, phone)
        }
    }

    fun configureAdminAccountFull(
        target: AdminAccount,
        newUsername: String,
        displayName: String,
        email: String,
        newPassword: String?,
        phone: String = target.phone
    ) {
        val label = newUsername.trim().ifBlank { target.username }
        runAction("Updated admin '@$label'.") {
            adminAuthRepo.updateAdminConfiguration(
                currentAdmin = currentAdmin,
                target = target,
                displayName = displayName,
                email = email,
                newPassword = newPassword,
                phone = phone,
                newUsername = newUsername
            )
        }
    }

    fun toggleAdminActive(target: AdminAccount, active: Boolean) {
        runAction("Admin '${target.username}' ${if (active) "activated" else "deactivated"}.") {
            adminAuthRepo.setAdminActiveStatus(currentAdmin, target, active)
        }
    }

    fun setAdminLifecycleStatus(target: AdminAccount, status: AdminAccountStatus) {
        runAction("Admin '${target.username}' status set to ${status.label}.") {
            adminAuthRepo.setAdminLifecycleStatus(currentAdmin, target, status)
        }
    }

    fun approvePendingAdmin(target: AdminAccount, permissions: List<String> = AdminPermission.DEFAULT_STANDARD_KEYS) {
        runAction("Approved admin request '${target.username}'.") {
            adminAuthRepo.approvePendingAdmin(currentAdmin, target, permissions)
        }
    }

    fun rejectPendingAdmin(target: AdminAccount, reason: String = "") {
        runAction("Rejected admin request '${target.username}'.") {
            adminAuthRepo.rejectPendingAdmin(currentAdmin, target, reason)
        }
    }

    fun resetAdminPassword(target: AdminAccount, newPassword: String, superAdminPassword: String) {
        runAction("Password reset for '${target.username}'. Active sessions revoked.") {
            adminAuthRepo.resetAdminPassword(currentAdmin, target, newPassword, superAdminPassword)
        }
    }

    fun generateTemporaryPassword(target: AdminAccount, superAdminPassword: String) {
        viewModelScope.launch {
            _busy.value = true
            _errorBanner.value = null
            val res = adminAuthRepo.generateTemporaryPassword(currentAdmin, target, superAdminPassword)
            _busy.value = false
            res.onSuccess { tempResult ->
                _generatedTempPassword.value = tempResult
                _feedback.value = "Generated one-time 24h temporary password for '${target.username}'."
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Failed to generate temporary password."
            }
        }
    }

    fun updateAdminPermissions(target: AdminAccount, permissions: List<String>, superAdminPassword: String) {
        runAction("Updated permissions for '${target.username}'.") {
            adminAuthRepo.updateAdminPermissions(currentAdmin, target, permissions, superAdminPassword)
        }
    }

    fun unlockAdminAccount(target: AdminAccount) {
        runAction("Unlocked account '${target.username}'.") {
            adminAuthRepo.unlockAdminAccount(currentAdmin, target)
        }
    }

    fun softDeleteAdminAccount(target: AdminAccount, superAdminPassword: String? = null) {
        runAction("Admin '${target.username}' removed; audit history preserved.") {
            adminAuthRepo.softDeleteAdminAccount(currentAdmin, target, superAdminPassword)
        }
    }

    fun deleteAdminAccount(target: AdminAccount) {
        softDeleteAdminAccount(target, superAdminPassword = null)
    }

    fun runGovernanceMigration() {
        viewModelScope.launch {
            _busy.value = true
            _errorBanner.value = null
            val res = AdminGovernanceMigration.runIdempotentAdditiveBackfill(db, currentAdmin)
            _busy.value = false
            res.onSuccess { report ->
                _migrationReport.value = report
                _feedback.value = "Migration complete: ${report.migratedAccounts} account(s) updated."
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Migration failed."
            }
        }
    }

    fun changeOwnPassword(currentPassword: String, newPassword: String) {
        runAction("Your password has been updated.") {
            adminAuthRepo.changeOwnPassword(currentAdmin, currentPassword, newPassword)
        }
    }

    fun updateWorkspaceSettings(workspaceName: String, currencySymbol: String, newSharedKey: String?) {
        runAction("Workspace settings saved.") {
            adminAuthRepo.updateSharedSettings(currentAdmin, workspaceName, currencySymbol, newSharedKey)
        }
    }

    fun refreshTrustedDeviceStatus() {
        if (!currentAdmin.isMainSuperAdmin) return
        viewModelScope.launch {
            adminAuthRepo.fetchTrustedDeviceStatus()
                .onSuccess { status -> _trustedDeviceStatus.value = status }
        }
    }

    fun trustCurrentDevice() {
        viewModelScope.launch {
            _busy.value = true
            val res = adminAuthRepo.bindCurrentDeviceAsTrusted(currentAdmin)
            _busy.value = false
            res.onSuccess { record ->
                _trustedDeviceStatus.value = com.example.data.remote.TrustedDeviceStatus.ThisDeviceTrusted(record)
                _feedback.value = "This device is now your sole trusted device (passwordless open enabled)."
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Could not register this device."
            }
        }
    }

    fun revokeTrustedDevice() {
        viewModelScope.launch {
            _busy.value = true
            val res = adminAuthRepo.revokeTrustedDevice(currentAdmin)
            _busy.value = false
            res.onSuccess {
                _trustedDeviceStatus.value = com.example.data.remote.TrustedDeviceStatus.NoneRegistered
                _feedback.value = "Trusted device removed. ID and password are now required on all devices."
            }.onFailure { err ->
                _errorBanner.value = err.localizedMessage ?: "Could not revoke trusted device."
            }
        }
    }

    fun seedSampleData() {
        runAction("Sample picnic data loaded into database.") {
            SampleDataSeeder.seedDevelopmentData(db, currentAdmin)
        }
    }

    suspend fun logSignOut() {
        adminAuthRepo.logSignOut(currentAdmin)
    }

    private data class CorePart(
        val plans: List<PicnicPlan>,
        val participants: List<Participant>,
        val registrations: List<PicnicParticipant>,
        val payments: List<Payment>,
        val expenses: List<Expense>
    )

    private data class AdminPart(
        val settings: SharedAuthSettings?,
        val admins: List<AdminAccount>,
        val logs: List<ActivityLog>
    )

    private companion object {
        const val TAG = "PicnicVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}

internal fun computeWorkspaceState(
    settings: SharedAuthSettings?,
    plans: List<PicnicPlan>,
    participants: List<Participant>,
    registrations: List<PicnicParticipant>,
    payments: List<Payment>,
    expenses: List<Expense>,
    admins: List<AdminAccount>,
    logs: List<ActivityLog>
): WorkspaceDataState {
    val activeRegs = registrations.filter { it.active }
    val validPayments = payments.filter { !it.voided }

    val planSummaries = plans.map { plan ->
        val planRegs = activeRegs.filter { it.picnicPlanId == plan.id }
        val planPayments = validPayments.filter { it.picnicPlanId == plan.id }
        val planExpenses = expenses.filter { it.picnicPlanId == plan.id }
        val payable = planRegs.sumOf { it.amountPayable }
        val collected = planPayments.sumOf { it.amount }
        val pending = planRegs.sumOf { it.remainingBalance }
        val expTotal = planExpenses.sumOf { it.amount }
        PlanFinancialSummary(
            plan = plan,
            registrations = planRegs,
            payments = planPayments,
            expenses = planExpenses,
            totalPayable = payable,
            totalCollected = collected,
            totalPending = pending,
            totalExpenses = expTotal,
            remainingFund = collected - expTotal
        )
    }

    val participantSummaries = participants.map { person ->
        val personRegs = registrations.filter { it.participantId == person.id && it.active }
        val payable = personRegs.sumOf { it.amountPayable }
        val paid = personRegs.sumOf { it.amountPaid }
        val remaining = max(0.0, payable - paid)
        val status = when {
            personRegs.isEmpty() -> PaymentStatus.PENDING
            remaining <= 0.009 -> PaymentStatus.PAID
            paid > 0.009 -> PaymentStatus.PARTIAL
            else -> PaymentStatus.PENDING
        }
        ParticipantSummary(
            participant = person,
            registrations = personRegs,
            totalPayable = payable,
            totalPaid = paid,
            remainingBalance = remaining,
            aggregateStatus = status
        )
    }

    val totalPayable = activeRegs.sumOf { it.amountPayable }
    val totalCollected = validPayments.sumOf { it.amount }
    val totalPending = activeRegs.sumOf { it.remainingBalance }
    val totalExpenses = expenses.sumOf { it.amount }
    val remainingBalance = totalCollected - totalExpenses

    val expenseByCategory = ExpenseCategory.entries.associateWith { cat ->
        expenses.filter { it.categoryEnum == cat }.sumOf { it.amount }
    }.filterValues { it > 0.0 }

    val recentParticipants = participantSummaries
        .sortedWith(
            compareByDescending<ParticipantSummary> { it.participant.createdAt?.seconds ?: 0L }
                .thenByDescending { it.participant.registrationDate }
        )
        .take(5)
    val recentPayments = validPayments.take(5)
    val upcomingPlans = planSummaries
        .filter { it.plan.statusEnum == PicnicStatus.UPCOMING || it.plan.statusEnum == PicnicStatus.DRAFT }
        .take(4)

    val dashboard = DashboardSummary(
        totalParticipants = participantSummaries.size,
        totalPayable = totalPayable,
        totalCollected = totalCollected,
        totalPending = totalPending,
        totalExpenses = totalExpenses,
        remainingBalance = remainingBalance,
        totalPlans = plans.size,
        totalAdmins = admins.count { it.active },
        paidCount = participantSummaries.count { it.registrations.isNotEmpty() && it.aggregateStatus == PaymentStatus.PAID },
        partialCount = participantSummaries.count { it.aggregateStatus == PaymentStatus.PARTIAL },
        pendingCount = participantSummaries.count { it.registrations.isEmpty() || it.aggregateStatus == PaymentStatus.PENDING },
        expenseByCategory = expenseByCategory,
        recentParticipants = recentParticipants,
        recentPayments = recentPayments,
        upcomingPlans = upcomingPlans
    )

    return WorkspaceDataState(
        settings = settings,
        plans = plans,
        participants = participants,
        registrations = registrations,
        payments = payments,
        expenses = expenses,
        admins = admins,
        logs = logs,
        participantSummaries = participantSummaries,
        planSummaries = planSummaries,
        dashboard = dashboard
    )
}
