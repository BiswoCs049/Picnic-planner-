package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.max
import kotlin.math.roundToLong

enum class AdminRole(val label: String) {
    SUPER_ADMIN("Super Admin"),
    ADMIN("Admin");

    companion object {
        fun fromRaw(raw: String?): AdminRole =
            entries.firstOrNull { it.name == raw } ?: ADMIN
    }
}

enum class AdminAccountStatus(val label: String) {
    PENDING("Pending"),
    ACTIVE("Active"),
    INACTIVE("Inactive"),
    SUSPENDED("Suspended"),
    REJECTED("Rejected");

    companion object {
        fun fromRaw(raw: String?, activeFallback: Boolean = true): AdminAccountStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
                ?: if (activeFallback) ACTIVE else INACTIVE
    }
}

enum class AdminPermission(
    val key: String,
    val label: String,
    val description: String
) {
    VIEW_PLANS("view_plans", "View Plans", "Browse picnic plans, itineraries, and budgets"),
    MANAGE_PLANS("manage_plans", "Manage Plans", "Create, edit, complete, or archive picnic plans"),
    VIEW_PARTICIPANTS("view_participants", "View People", "View participant directory and balances"),
    MANAGE_PARTICIPANTS("manage_participants", "Manage People", "Add, edit, enroll, or bulk-import participants"),
    VIEW_PAYMENTS("view_payments", "View Payments", "Inspect payment records and receipts"),
    MANAGE_PAYMENTS("manage_payments", "Manage Payments", "Record, edit, or delete payments"),
    VIEW_EXPENSES("view_expenses", "View Expenses", "View categorized picnic expenses"),
    MANAGE_EXPENSES("manage_expenses", "Manage Expenses", "Add, edit, or delete expense entries"),
    VIEW_REPORTS("view_reports", "View Reports", "Preview and export CSV, XLSX, and PDF reports"),
    VIEW_ACTIVITY_LOGS("view_activity_logs", "View Audit Logs", "Inspect workspace activity history");

    companion object {
        val ALL_KEYS: List<String> = entries.map { it.key }
        val DEFAULT_STANDARD_KEYS: List<String> = entries.map { it.key }
        val READ_ONLY_KEYS: List<String> = listOf(
            VIEW_PLANS.key,
            VIEW_PARTICIPANTS.key,
            VIEW_PAYMENTS.key,
            VIEW_EXPENSES.key,
            VIEW_REPORTS.key,
            VIEW_ACTIVITY_LOGS.key
        )

        fun fromKey(key: String?): AdminPermission? =
            entries.firstOrNull { it.key == key }

        fun normalizeList(raw: List<String>?, isSuperAdmin: Boolean): List<String> {
            if (isSuperAdmin) return ALL_KEYS
            if (raw == null) return DEFAULT_STANDARD_KEYS
            val validSet = ALL_KEYS.toSet()
            return raw.filter { it in validSet }.distinct()
        }
    }
}

data class TemporaryPasswordResult(
    val accountKey: String,
    val username: String,
    val temporaryPassword: String,
    val expiresAtMillis: Long
)

enum class PicnicStatus(val label: String) {
    DRAFT("Draft"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): PicnicStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class AttendanceStatus(val label: String) {
    CONFIRMED("Confirm"),
    DENIED("Deny"),
    MAYBE("Maybe");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CONFIRMED
    }
}

enum class PaymentStatus(val label: String) {
    PAID("Paid"),
    PARTIAL("Partial"),
    PENDING("Pending");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    BANK_TRANSFER("Bank Transfer"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

enum class ExpenseCategory(val label: String) {
    TRANSPORTATION("Transportation"),
    FOOD_AND_GROCERIES("Food & Groceries"),
    ACCOMMODATION("Accommodation"),
    TICKETS_AND_FEES("Tickets & Entry Fees"),
    DECORATIONS("Decorations"),
    MISCELLANEOUS("Miscellaneous");

    companion object {
        fun fromRaw(raw: String?): ExpenseCategory =
            entries.firstOrNull { it.name == raw } ?: MISCELLANEOUS
    }
}

@Keep
@IgnoreExtraProperties
data class SharedAuthSettings(
    @DocumentId val id: String = "",
    val workspaceName: String = "Meadow Picnic Club",
    val currencySymbol: String = "$",
    val sharedKeyHash: String = "",
    val sharedKeySalt: String = "",
    val superAdminUid: String = "",
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminAccount(
    @DocumentId val id: String = "",
    val accountKey: String = "",
    val username: String = "",
    val displayName: String = "",
    val phone: String = "",
    val email: String = "",
    val role: String = AdminRole.ADMIN.name,
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val active: Boolean = true,
    val status: String = "",
    val permissions: List<String>? = null,
    val mustChangePassword: Boolean = false,
    val tempPasswordExpiresAt: Timestamp? = null,
    val failedAttempts: Int = 0,
    val lockedUntil: Timestamp? = null,
    val lastLoginAt: Timestamp? = null,
    val lastLoginClient: String = "",
    val sessionVersion: Long = 1L,
    val deletedAt: Timestamp? = null,
    val deletedBy: String = "",
    val linkedUid: String = "",
    val createdByUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: AdminRole
        get() {
            if (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey)) {
                return AdminRole.SUPER_ADMIN
            }
            if (accountKey == "super_dummy" || accountKey == "superadmin" || (accountKey.isBlank() && username.isBlank())) {
                return AdminRole.fromRaw(role)
            }
            return AdminRole.ADMIN
        }
    val effectiveDisplayName: String
        get() {
            if (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey)) {
                return PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            }
            return displayName.ifBlank { username }
        }
    val effectiveUsername: String
        get() {
            if (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey)) {
                return PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            }
            return username
        }
    val isSoftDeleted: Boolean get() = deletedAt != null
    val statusEnum: AdminAccountStatus
        get() {
            if (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey)) {
                return AdminAccountStatus.ACTIVE
            }
            if (isSoftDeleted) return AdminAccountStatus.INACTIVE
            return AdminAccountStatus.fromRaw(status.ifBlank { null }, active)
        }
    val effectivePermissions: List<String>
        get() = AdminPermission.normalizeList(permissions, roleEnum == AdminRole.SUPER_ADMIN)
    val isPasswordSet: Boolean get() = passwordHash.isNotBlank() && passwordSalt.isNotBlank()
    val isLockedNow: Boolean
        get() = lockedUntil != null && lockedUntil.toDate().time > System.currentTimeMillis()
    val isTempPasswordExpired: Boolean
        get() = mustChangePassword && tempPasswordExpiresAt != null &&
            tempPasswordExpiresAt.toDate().time <= System.currentTimeMillis()
}

@Keep
@IgnoreExtraProperties
data class AdminSession(
    @DocumentId val id: String = "",
    val uid: String = "",
    val accountKey: String = "",
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val role: String = AdminRole.ADMIN.name,
    val permissions: List<String>? = null,
    val sessionVersion: Long = 1L,
    val mustChangePassword: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: AdminRole get() = AdminRole.fromRaw(role)
    val isSuperAdmin: Boolean get() = roleEnum == AdminRole.SUPER_ADMIN
    val isMainSuperAdmin: Boolean
        get() = isSuperAdmin && (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey) || accountKey.isBlank() || accountKey == "super_dummy" || accountKey == "superadmin")
    val effectiveUsername: String
        get() = if (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey)) {
            PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
        } else {
            username
        }
    val effectiveDisplayName: String
        get() = if (PicnicFinancialMath.isMasterSuperAdmin(email, username, accountKey)) {
            PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
        } else {
            displayName.ifBlank { username }
        }
    val effectivePermissions: List<String>
        get() = AdminPermission.normalizeList(permissions, isSuperAdmin)

    fun hasPermission(permission: AdminPermission): Boolean {
        if (isMainSuperAdmin || isSuperAdmin) return true
        return permission.key in effectivePermissions
    }
}

@Keep
@IgnoreExtraProperties
data class PicnicPlan(
    @DocumentId val id: String = "",
    val name: String = "",
    val destination: String = "",
    val picnicDate: String = "",
    val startTime: String = "",
    val returnTime: String = "",
    val startingLocation: String = "",
    val transportationDetails: String = "",
    val estimatedBudget: Double = 0.0,
    val perPersonContribution: Double = PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT,
    val foodMenu: String = "",
    val activities: String = "",
    val specialInstructions: String = "",
    val description: String = "",
    val status: String = PicnicStatus.UPCOMING.name,
    val archived: Boolean = false,
    val createdByUid: String = "",
    val createdByUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: PicnicStatus get() = PicnicStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class Participant(
    @DocumentId val id: String = "",
    val fullName: String = "",
    val phone: String = "",
    val address: String = "",
    val registrationDate: String = "",
    val notes: String = "",
    val attendanceStatus: String = AttendanceStatus.CONFIRMED.name,
    val archived: Boolean = false,
    val createdByUid: String = "",
    val createdByUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val attendanceStatusEnum: AttendanceStatus get() = AttendanceStatus.fromRaw(attendanceStatus)
}

@Keep
@IgnoreExtraProperties
data class PicnicParticipant(
    @DocumentId val id: String = "",
    val picnicPlanId: String = "",
    val picnicPlanName: String = "",
    val participantId: String = "",
    val participantName: String = "",
    val registrationDate: String = "",
    val amountPayable: Double = 0.0,
    val amountPaid: Double = 0.0,
    val remainingBalance: Double = 0.0,
    val paymentStatus: String = PaymentStatus.PENDING.name,
    val attendanceStatus: String = AttendanceStatus.CONFIRMED.name,
    val notes: String = "",
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val paymentStatusEnum: PaymentStatus get() = PaymentStatus.fromRaw(paymentStatus)
    val attendanceStatusEnum: AttendanceStatus get() = AttendanceStatus.fromRaw(attendanceStatus)
}

@Keep
@IgnoreExtraProperties
data class Payment(
    @DocumentId val id: String = "",
    val transactionCode: String = "",
    val picnicPlanId: String = "",
    val picnicPlanName: String = "",
    val participantId: String = "",
    val participantName: String = "",
    val registrationId: String = "",
    val amount: Double = 0.0,
    val paymentDate: String = "",
    val method: String = PaymentMethod.CASH.name,
    val reference: String = "",
    val description: String = "",
    val overpaymentAuthorized: Boolean = false,
    val recordedByUid: String = "",
    val recordedByUsername: String = "",
    val voided: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val methodEnum: PaymentMethod get() = PaymentMethod.fromRaw(method)
}

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val title: String = "",
    val category: String = ExpenseCategory.MISCELLANEOUS.name,
    val amount: Double = 0.0,
    val expenseDate: String = "",
    val paidTo: String = "",
    val description: String = "",
    val picnicPlanId: String = "",
    val picnicPlanName: String = "",
    val addedByUid: String = "",
    val addedByUsername: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ExpenseCategory get() = ExpenseCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val adminUid: String = "",
    val adminUsername: String = "",
    val actorUsername: String = "",
    val targetAccountKey: String = "",
    val actionType: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    val details: String = "",
    val oldValues: String = "",
    val newValues: String = "",
    val clientInfo: String = "",
    val result: String = "SUCCESS",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val effectiveActor: String get() = actorUsername.ifBlank { adminUsername }
    val effectiveResult: String get() = result.ifBlank { "SUCCESS" }
}

data class ParticipantSummary(
    val participant: Participant,
    val registrations: List<PicnicParticipant>,
    val totalPayable: Double,
    val totalPaid: Double,
    val remainingBalance: Double,
    val aggregateStatus: PaymentStatus
)

data class PlanFinancialSummary(
    val plan: PicnicPlan,
    val registrations: List<PicnicParticipant>,
    val payments: List<Payment>,
    val expenses: List<Expense>,
    val totalPayable: Double,
    val totalCollected: Double,
    val totalPending: Double,
    val totalExpenses: Double,
    val remainingFund: Double
)

data class DashboardSummary(
    val totalParticipants: Int = 0,
    val totalPayable: Double = 0.0,
    val totalCollected: Double = 0.0,
    val totalPending: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val remainingBalance: Double = 0.0,
    val totalPlans: Int = 0,
    val totalAdmins: Int = 0,
    val paidCount: Int = 0,
    val partialCount: Int = 0,
    val pendingCount: Int = 0,
    val expenseByCategory: Map<ExpenseCategory, Double> = emptyMap(),
    val recentParticipants: List<ParticipantSummary> = emptyList(),
    val recentPayments: List<Payment> = emptyList(),
    val upcomingPlans: List<PlanFinancialSummary> = emptyList()
)

data class WorkspaceAuthStatus(
    val isWorkspaceInitialized: Boolean,
    val workspaceName: String,
    val activeAdminSession: AdminSession?
)

data class RecalculatedRegistration(
    val amountPayable: Double,
    val amountPaid: Double,
    val remainingBalance: Double,
    val paymentStatus: PaymentStatus
)

sealed class PaymentValidationResult(
    val isValid: Boolean,
    open val message: String
) {
    data class InvalidAmount(
        override val message: String,
        val shortfallToMin: Double = 0.0
    ) : PaymentValidationResult(isValid = false, message = message)

    data class ValidPartial(
        val cleanAmount: Double,
        val remainingAfter: Double,
        override val message: String
    ) : PaymentValidationResult(isValid = true, message = message)

    data class ValidExact(
        val cleanAmount: Double,
        override val message: String
    ) : PaymentValidationResult(isValid = true, message = message)

    data class ValidExtra(
        val cleanAmount: Double,
        val extraContribution: Double,
        override val message: String
    ) : PaymentValidationResult(isValid = true, message = message)
}

data class CollectionSummary(
    val totalCollected: Double = 0.0,
    val count: Int = 0,
    val averageAmount: Double = 0.0,
    val minAmount: Double = 0.0,
    val maxAmount: Double = 0.0,
    val extraCount: Int = 0
)

object PicnicFinancialMath {
    const val MASTER_SUPER_ADMIN_EMAIL = "biswoprakash337@gmail.com"
    const val MASTER_SUPER_ADMIN_ACCOUNT_KEY = "biswo"
    const val MASTER_SUPER_ADMIN_USERNAME = "biswo.py"
    const val MASTER_SUPER_ADMIN_ALIAS = "biswo1234"
    const val MASTER_AUTH_KEY = "123456"
    const val DEFAULT_CONTRIBUTION_AMOUNT = 500.0
    const val MIN_PAYMENT_AMOUNT = 300.0

    fun isMasterSuperAdminEmail(email: String?): Boolean =
        email.orEmpty().trim().equals(MASTER_SUPER_ADMIN_EMAIL, ignoreCase = true)

    fun isMasterSuperAdmin(email: String?, username: String = "", accountKey: String = ""): Boolean {
        if (isMasterSuperAdminEmail(email)) return true
        val normUser = normalizeAccountKey(username)
        val normKey = normalizeAccountKey(accountKey)
        return normUser == MASTER_SUPER_ADMIN_ACCOUNT_KEY ||
            normUser == "biswopy" ||
            normUser == normalizeAccountKey(MASTER_SUPER_ADMIN_USERNAME) ||
            normUser == MASTER_SUPER_ADMIN_ALIAS ||
            normKey == MASTER_SUPER_ADMIN_ACCOUNT_KEY ||
            normKey == "biswopy" ||
            normKey == normalizeAccountKey(MASTER_SUPER_ADMIN_USERNAME) ||
            normKey == MASTER_SUPER_ADMIN_ALIAS
    }

    fun isLegacyExtraSuperAdmin(accountKey: String, username: String, email: String, role: String): Boolean {
        if (isMasterSuperAdmin(email, username, accountKey)) return false
        val slug = (username + accountKey).lowercase().replace(Regex("[^a-z0-9]"), "")
        return slug.contains("alokkumar") || role == AdminRole.SUPER_ADMIN.name
    }

    fun canManageAdmins(currentAdmin: AdminSession, workspaceSuperAdminUid: String?): Boolean {
        if (!currentAdmin.isSuperAdmin) return false
        if (isMasterSuperAdmin(currentAdmin.email, currentAdmin.username, currentAdmin.accountKey)) return true
        if (!workspaceSuperAdminUid.isNullOrBlank()) {
            return currentAdmin.uid == workspaceSuperAdminUid
        }
        return true
    }

    fun roundCents(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun normalizeAccountKey(username: String): String =
        username.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_")

    fun computePaymentStatus(payable: Double, paid: Double): PaymentStatus {
        val remaining = roundCents(payable - paid)
        return when {
            remaining <= 0.009 -> PaymentStatus.PAID
            paid > 0.009 -> PaymentStatus.PARTIAL
            else -> PaymentStatus.PENDING
        }
    }

    fun quickPaymentOptions(): List<Int> = listOf(300, 500, 750, 1000, 1500)

    fun formatCompactAmount(amount: Double): String {
        val clean = roundCents(amount)
        return if (clean % 1.0 == 0.0) clean.toLong().toString()
        else String.format(java.util.Locale.US, "%.2f", clean)
    }

    fun computeExtraContribution(remainingBalance: Double, paymentAmount: Double): Double {
        if (paymentAmount.isNaN() || paymentAmount.isInfinite()) return 0.0
        val cleanRemaining = max(0.0, roundCents(remainingBalance))
        val cleanAmount = roundCents(paymentAmount)
        return if (cleanAmount > cleanRemaining + 0.009) roundCents(cleanAmount - cleanRemaining) else 0.0
    }

    fun validatePaymentInput(
        amount: Double,
        remainingBalance: Double,
        currency: String = ""
    ): PaymentValidationResult {
        val minFormatted = "$currency${formatCompactAmount(MIN_PAYMENT_AMOUNT)}"
        val defaultFormatted = "$currency${formatCompactAmount(DEFAULT_CONTRIBUTION_AMOUNT)}"
        if (amount.isNaN() || amount.isInfinite() || amount <= 0.0) {
            return PaymentValidationResult.InvalidAmount(
                message = "Enter a valid amount of at least $minFormatted (default is $defaultFormatted).",
                shortfallToMin = MIN_PAYMENT_AMOUNT
            )
        }
        val cleanAmount = roundCents(amount)
        if (cleanAmount < MIN_PAYMENT_AMOUNT) {
            val shortfall = roundCents(MIN_PAYMENT_AMOUNT - cleanAmount)
            return PaymentValidationResult.InvalidAmount(
                message = "Add $currency${formatCompactAmount(shortfall)} more to reach the minimum payment of $minFormatted (default is $defaultFormatted).",
                shortfallToMin = shortfall
            )
        }
        val cleanRemaining = max(0.0, roundCents(remainingBalance))
        val extra = computeExtraContribution(cleanRemaining, cleanAmount)
        return when {
            extra > 0.009 -> PaymentValidationResult.ValidExtra(
                cleanAmount = cleanAmount,
                extraContribution = extra,
                message = "Includes +$currency${formatCompactAmount(extra)} extra contribution — allowed and marked on receipt."
            )
            cleanRemaining > 0.009 && cleanAmount >= cleanRemaining - 0.009 -> PaymentValidationResult.ValidExact(
                cleanAmount = cleanAmount,
                message = "Settles the full remaining balance of $currency${formatCompactAmount(cleanRemaining)}."
            )
            else -> {
                val after = max(0.0, roundCents(cleanRemaining - cleanAmount))
                PaymentValidationResult.ValidPartial(
                    cleanAmount = cleanAmount,
                    remainingAfter = after,
                    message = "Partial payment accepted. Remaining balance after payment: $currency${formatCompactAmount(after)}."
                )
            }
        }
    }

    fun computeCollectionSummary(payments: List<Payment>): CollectionSummary {
        val active = payments.filter { !it.voided && it.amount > 0.0 }
        if (active.isEmpty()) return CollectionSummary()
        val total = roundCents(active.sumOf { it.amount })
        val count = active.size
        return CollectionSummary(
            totalCollected = total,
            count = count,
            averageAmount = roundCents(total / count),
            minAmount = roundCents(active.minOf { it.amount }),
            maxAmount = roundCents(active.maxOf { it.amount }),
            extraCount = active.count { it.overpaymentAuthorized }
        )
    }

    fun buildPaymentFeedbackMessage(
        currency: String,
        participantName: String,
        amount: Double,
        remainingAfter: Double,
        extraAmount: Double
    ): String {
        val amountText = "$currency${formatCompactAmount(amount)}"
        return when {
            extraAmount > 0.009 ->
                "Recorded $amountText for $participantName (includes +$currency${formatCompactAmount(extraAmount)} extra contribution)."
            remainingAfter <= 0.009 ->
                "Recorded $amountText for $participantName — balance is now fully paid."
            else ->
                "Recorded $amountText for $participantName — $currency${formatCompactAmount(remainingAfter)} remaining."
        }
    }

    fun validatePaymentAmount(amount: Double): Double {
        require(!amount.isNaN() && !amount.isInfinite()) {
            "Enter a valid payment amount of at least ${MIN_PAYMENT_AMOUNT.toInt()} (default is ${DEFAULT_CONTRIBUTION_AMOUNT.toInt()})."
        }
        val cleanAmount = roundCents(amount)
        if (cleanAmount < MIN_PAYMENT_AMOUNT) {
            val shortfall = roundCents(MIN_PAYMENT_AMOUNT - max(0.0, cleanAmount))
            throw IllegalArgumentException(
                "Minimum payment amount is ${MIN_PAYMENT_AMOUNT.toInt()} (add ${formatCompactAmount(shortfall)} more). Default is ${DEFAULT_CONTRIBUTION_AMOUNT.toInt()}, and any amount of ${MIN_PAYMENT_AMOUNT.toInt()} or more is allowed."
            )
        }
        return cleanAmount
    }

    fun applyNewPayment(
        payable: Double,
        currentPaid: Double,
        paymentAmount: Double,
        overpaymentAuthorized: Boolean
    ): RecalculatedRegistration {
        val cleanAmount = validatePaymentAmount(paymentAmount)
        val newPaid = roundCents(currentPaid + cleanAmount)
        val newRemaining = max(0.0, roundCents(payable - newPaid))
        return RecalculatedRegistration(
            amountPayable = roundCents(payable),
            amountPaid = newPaid,
            remainingBalance = newRemaining,
            paymentStatus = computePaymentStatus(payable, newPaid)
        )
    }

    fun applyEditedPayment(
        payable: Double,
        currentPaid: Double,
        oldAmount: Double,
        newAmount: Double,
        overpaymentAuthorized: Boolean
    ): RecalculatedRegistration {
        val cleanAmount = validatePaymentAmount(newAmount)
        val paidWithoutOld = max(0.0, roundCents(currentPaid - oldAmount))
        val newPaid = roundCents(paidWithoutOld + cleanAmount)
        val newRemaining = max(0.0, roundCents(payable - newPaid))
        return RecalculatedRegistration(
            amountPayable = roundCents(payable),
            amountPaid = newPaid,
            remainingBalance = newRemaining,
            paymentStatus = computePaymentStatus(payable, newPaid)
        )
    }

    fun applyDeletedPayment(
        payable: Double,
        currentPaid: Double,
        deletedAmount: Double
    ): RecalculatedRegistration {
        val newPaid = max(0.0, roundCents(currentPaid - deletedAmount))
        val newRemaining = max(0.0, roundCents(payable - newPaid))
        return RecalculatedRegistration(
            amountPayable = roundCents(payable),
            amountPaid = newPaid,
            remainingBalance = newRemaining,
            paymentStatus = computePaymentStatus(payable, newPaid)
        )
    }
}
