package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.ActivityLog
import com.example.data.model.AdminPermission
import com.example.data.model.AdminSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.Participant
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToLong

data class BulkParticipantEntry(
    val fullName: String,
    val phone: String = "",
    val address: String = "",
    val notes: String = ""
)

class PicnicRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing data.")

    private fun requirePermission(admin: AdminSession, permission: AdminPermission) {
        if (!admin.hasPermission(permission)) {
            throw SecurityException("403 Forbidden: Missing permission '${permission.label}'.")
        }
    }

    private fun roundCents(value: Double): Double = PicnicFinancialMath.roundCents(value)

    private fun computePaymentStatus(payable: Double, paid: Double): PaymentStatus =
        PicnicFinancialMath.computePaymentStatus(payable, paid)

    private fun todayString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun generateTxnCode(): String {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        val suffix = UUID.randomUUID().toString().take(4).uppercase(Locale.US)
        return "TXN-$datePart-$suffix"
    }

    // --- REALTIME OBSERVATION FLOWS & OPTIMIZED QUERIES ---

    fun observePicnicPlans(): Flow<List<PicnicPlan>> = observeCollection(
        path = "picnic_plans",
        query = db.collection("picnic_plans").whereEqualTo("archived", false),
        clazz = PicnicPlan::class.java
    ) { list -> list.sortedBy { it.picnicDate } }

    fun observeParticipants(): Flow<List<Participant>> = observeCollection(
        path = "participants",
        query = db.collection("participants").whereEqualTo("archived", false),
        clazz = Participant::class.java
    ) { list -> list.sortedBy { it.fullName.lowercase() } }

    fun observeRegistrations(): Flow<List<PicnicParticipant>> = observeCollection(
        path = "picnic_participants",
        query = db.collection("picnic_participants").whereEqualTo("active", true),
        clazz = PicnicParticipant::class.java
    ) { list -> list.sortedBy { it.participantName.lowercase() } }

    fun observePayments(limitCount: Long = 100): Flow<List<Payment>> = observeCollection(
        path = "payments",
        query = db.collection("payments").whereEqualTo("voided", false).limit(limitCount),
        clazz = Payment::class.java
    ) { list ->
        list.sortedWith(
            compareByDescending<Payment> { it.paymentDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }

    fun observeExpenses(limitCount: Long = 100): Flow<List<Expense>> = observeCollection(
        path = "expenses",
        query = db.collection("expenses").limit(limitCount),
        clazz = Expense::class.java
    ) { list ->
        list.sortedWith(
            compareByDescending<Expense> { it.expenseDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }

    fun observeActivityLogs(limitCount: Long = 100): Flow<List<ActivityLog>> = observeCollection(
        path = "activity_logs",
        query = db.collection("activity_logs").orderBy("createdAt", Query.Direction.DESCENDING).limit(limitCount),
        clazz = ActivityLog::class.java
    ) { list -> list }

    fun observePaymentsForPlan(planId: String): Flow<List<Payment>> = observeCollection(
        path = "payments",
        query = db.collection("payments").whereEqualTo("picnicPlanId", planId).whereEqualTo("voided", false),
        clazz = Payment::class.java
    ) { list ->
        list.sortedWith(
            compareByDescending<Payment> { it.paymentDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }

    fun observeExpensesForPlan(planId: String): Flow<List<Expense>> = observeCollection(
        path = "expenses",
        query = db.collection("expenses").whereEqualTo("picnicPlanId", planId),
        clazz = Expense::class.java
    ) { list ->
        list.sortedWith(
            compareByDescending<Expense> { it.expenseDate }
                .thenByDescending { it.createdAt?.seconds ?: 0L }
        )
    }

    suspend fun getPaymentsPage(lastPaymentDate: String?, pageSize: Long = 50): Result<List<Payment>> {
        val path = "payments"
        return try {
            requireUserId()
            var q: Query = db.collection("payments")
                .whereEqualTo("voided", false)
                .orderBy("paymentDate", Query.Direction.DESCENDING)
                .limit(pageSize)
            if (!lastPaymentDate.isNullOrBlank()) {
                q = q.startAfter(lastPaymentDate)
            }
            val snap = q.get().await()
            val list = snap.toObjects(Payment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun getExpensesPage(lastExpenseDate: String?, pageSize: Long = 50): Result<List<Expense>> {
        val path = "expenses"
        return try {
            requireUserId()
            var q: Query = db.collection("expenses")
                .orderBy("expenseDate", Query.Direction.DESCENDING)
                .limit(pageSize)
            if (!lastExpenseDate.isNullOrBlank()) {
                q = q.startAfter(lastExpenseDate)
            }
            val snap = q.get().await()
            val list = snap.toObjects(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private fun <T> observeCollection(
        path: String,
        query: Query,
        clazz: Class<T>,
        transform: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        emitAll(
            query.snapshots()
                .map { snap ->
                    val items = snap.toObjects(clazz, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    transform(items)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- PICNIC PLANS CRUD ---

    suspend fun savePicnicPlan(admin: AdminSession, plan: PicnicPlan): Result<String> {
        val isCreate = plan.id.isBlank()
        val planId = if (isCreate) UUID.randomUUID().toString() else plan.id
        val path = "picnic_plans/$planId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PLANS)
            val cleanName = plan.name.trim()
            val cleanDest = plan.destination.trim()
            require(cleanName.length in 2..100) { "Picnic name must be 2–100 characters." }
            require(cleanDest.length in 2..120) { "Destination must be 2–120 characters." }
            require(plan.picnicDate.trim().length in 8..20) { "Enter a valid picnic date (YYYY-MM-DD)." }
            require(plan.estimatedBudget >= 0.0) { "Estimated budget cannot be negative." }
            require(plan.perPersonContribution >= 0.0) { "Per-person contribution cannot be negative." }

            val batch = db.batch()
            val ref = db.collection("picnic_plans").document(planId)
            if (isCreate) {
                batch.set(
                    ref,
                    mapOf(
                        "name" to cleanName,
                        "destination" to cleanDest,
                        "picnicDate" to plan.picnicDate.trim(),
                        "startTime" to plan.startTime.trim(),
                        "returnTime" to plan.returnTime.trim(),
                        "startingLocation" to plan.startingLocation.trim(),
                        "transportationDetails" to plan.transportationDetails.trim(),
                        "estimatedBudget" to roundCents(plan.estimatedBudget),
                        "perPersonContribution" to roundCents(plan.perPersonContribution),
                        "foodMenu" to plan.foodMenu.trim(),
                        "activities" to plan.activities.trim(),
                        "specialInstructions" to plan.specialInstructions.trim(),
                        "description" to plan.description.trim(),
                        "status" to plan.statusEnum.name,
                        "archived" to false,
                        "createdByUid" to uid,
                        "createdByUsername" to admin.username,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    ref,
                    mapOf(
                        "name" to cleanName,
                        "destination" to cleanDest,
                        "picnicDate" to plan.picnicDate.trim(),
                        "startTime" to plan.startTime.trim(),
                        "returnTime" to plan.returnTime.trim(),
                        "startingLocation" to plan.startingLocation.trim(),
                        "transportationDetails" to plan.transportationDetails.trim(),
                        "estimatedBudget" to roundCents(plan.estimatedBudget),
                        "perPersonContribution" to roundCents(plan.perPersonContribution),
                        "foodMenu" to plan.foodMenu.trim(),
                        "activities" to plan.activities.trim(),
                        "specialInstructions" to plan.specialInstructions.trim(),
                        "description" to plan.description.trim(),
                        "status" to plan.statusEnum.name,
                        "archived" to plan.archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = if (isCreate) "PLAN_CREATED" else "PLAN_UPDATED",
                entityType = "PICNIC_PLAN",
                entityId = planId,
                summary = "${if (isCreate) "Created" else "Updated"} picnic plan '$cleanName'",
                details = "Destination: $cleanDest, Date: ${plan.picnicDate}, Status: ${plan.statusEnum.label}"
            )
            batch.commit().await()
            Result.success(planId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePicnicPlanStatus(admin: AdminSession, plan: PicnicPlan, status: PicnicStatus): Result<Unit> {
        val path = "picnic_plans/${plan.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PLANS)
            val batch = db.batch()
            batch.update(
                db.collection("picnic_plans").document(plan.id),
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "PLAN_UPDATED",
                entityType = "PICNIC_PLAN",
                entityId = plan.id,
                summary = "Marked '${plan.name}' as ${status.label}",
                details = "Status changed from ${plan.statusEnum.label} to ${status.label}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrArchivePicnicPlan(admin: AdminSession, plan: PicnicPlan): Result<String> {
        val path = "picnic_plans/${plan.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PLANS)
            val hasPayments = !db.collection("payments")
                .whereEqualTo("picnicPlanId", plan.id).limit(1).get().await().isEmpty
            val hasExpenses = !db.collection("expenses")
                .whereEqualTo("picnicPlanId", plan.id).limit(1).get().await().isEmpty

            val batch = db.batch()
            val message: String
            if (hasPayments || hasExpenses) {
                batch.update(
                    db.collection("picnic_plans").document(plan.id),
                    mapOf(
                        "archived" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                addLogToBatch(
                    batch = batch,
                    adminUid = uid,
                    adminUsername = admin.username,
                    actionType = "PLAN_ARCHIVED",
                    entityType = "PICNIC_PLAN",
                    entityId = plan.id,
                    summary = "Archived picnic plan '${plan.name}'",
                    details = "Soft-archived to preserve historical financial records."
                )
                message = "Picnic plan archived to protect existing financial history."
            } else {
                val regs = db.collection("picnic_participants")
                    .whereEqualTo("picnicPlanId", plan.id).get().await()
                regs.documents.forEach { batch.delete(it.reference) }
                batch.delete(db.collection("picnic_plans").document(plan.id))
                addLogToBatch(
                    batch = batch,
                    adminUid = uid,
                    adminUsername = admin.username,
                    actionType = "PLAN_DELETED",
                    entityType = "PICNIC_PLAN",
                    entityId = plan.id,
                    summary = "Deleted picnic plan '${plan.name}'",
                    details = "Removed plan with no financial transactions."
                )
                message = "Picnic plan deleted."
            }
            batch.commit().await()
            Result.success(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PARTICIPANTS & REGISTRATIONS CRUD ---

    suspend fun addParticipant(
        admin: AdminSession,
        fullName: String,
        phone: String,
        address: String,
        registrationDate: String,
        notes: String,
        enrollPlan: PicnicPlan?,
        amountPayable: Double,
        attendanceStatus: AttendanceStatus = AttendanceStatus.CONFIRMED,
        initialPaidAmount: Double = 0.0,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        paymentReference: String = ""
    ): Result<String> {
        val participantId = UUID.randomUUID().toString()
        val path = "participants/$participantId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            val cleanName = fullName.trim()
            val cleanDate = registrationDate.trim().ifBlank { todayString() }
            require(cleanName.length in 2..100) { "Full name must be 2–100 characters." }
            require(amountPayable >= 0.0) { "Amount payable cannot be negative." }
            require(initialPaidAmount >= 0.0) { "Initial paid amount cannot be negative." }

            val batch = db.batch()
            batch.set(
                db.collection("participants").document(participantId),
                mapOf(
                    "fullName" to cleanName,
                    "phone" to phone.trim(),
                    "address" to address.trim(),
                    "registrationDate" to cleanDate,
                    "notes" to notes.trim(),
                    "attendanceStatus" to attendanceStatus.name,
                    "archived" to false,
                    "createdByUid" to uid,
                    "createdByUsername" to admin.username,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (enrollPlan != null) {
                val regId = UUID.randomUUID().toString()
                val payable = roundCents(amountPayable)
                val paid = roundCents(initialPaidAmount)
                val balance = roundCents(max(0.0, payable - paid))
                val status = computePaymentStatus(payable, paid)
                batch.set(
                    db.collection("picnic_participants").document(regId),
                    mapOf(
                        "picnicPlanId" to enrollPlan.id,
                        "picnicPlanName" to enrollPlan.name,
                        "participantId" to participantId,
                        "participantName" to cleanName,
                        "registrationDate" to cleanDate,
                        "amountPayable" to payable,
                        "amountPaid" to paid,
                        "remainingBalance" to balance,
                        "paymentStatus" to status.name,
                        "attendanceStatus" to attendanceStatus.name,
                        "notes" to notes.trim(),
                        "active" to true,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (paid > 0.0) {
                    PicnicFinancialMath.validatePaymentAmount(paid)
                    val payId = UUID.randomUUID().toString()
                    val txnCode = "TXN-" + System.currentTimeMillis().toString().takeLast(8) + "-" + (100..999).random()
                    val extraContribution = paid > payable + 0.009
                    batch.set(
                        db.collection("payments").document(payId),
                        mapOf(
                            "transactionCode" to txnCode,
                            "picnicPlanId" to enrollPlan.id,
                            "picnicPlanName" to enrollPlan.name,
                            "participantId" to participantId,
                            "participantName" to cleanName,
                            "registrationId" to regId,
                            "amount" to paid,
                            "paymentDate" to cleanDate,
                            "method" to paymentMethod.name,
                            "reference" to paymentReference.trim(),
                            "description" to if (extraContribution) "Payment on enrollment (includes extra contribution)" else "Payment on enrollment",
                            "overpaymentAuthorized" to extraContribution,
                            "recordedByUid" to uid,
                            "recordedByUsername" to admin.username,
                            "voided" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "PARTICIPANT_ADDED",
                entityType = "PARTICIPANT",
                entityId = participantId,
                summary = "Added participant '$cleanName' (${attendanceStatus.label})",
                details = if (enrollPlan != null) "Enrolled in '${enrollPlan.name}' (Payable: $amountPayable, Paid: $initialPaidAmount)" else "Added to directory"
            )
            batch.commit().await()
            Result.success(participantId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun bulkAddParticipants(
        admin: AdminSession,
        entries: List<BulkParticipantEntry>,
        registrationDate: String,
        enrollPlan: PicnicPlan?,
        perPersonPayable: Double
    ): Result<Int> {
        val path = "participants"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            val validEntries = entries.filter { it.fullName.trim().length >= 2 }
            require(validEntries.isNotEmpty()) { "Enter at least one valid participant name." }
            require(perPersonPayable >= 0.0) { "Amount payable cannot be negative." }
            val cleanDate = registrationDate.trim().ifBlank { todayString() }
            val payable = roundCents(perPersonPayable)
            val status = computePaymentStatus(payable, 0.0)

            val batch = db.batch()
            validEntries.forEach { entry ->
                val pId = UUID.randomUUID().toString()
                val name = entry.fullName.trim()
                batch.set(
                    db.collection("participants").document(pId),
                    mapOf(
                        "fullName" to name,
                        "phone" to entry.phone.trim(),
                        "address" to entry.address.trim(),
                        "registrationDate" to cleanDate,
                        "notes" to entry.notes.trim(),
                        "attendanceStatus" to AttendanceStatus.CONFIRMED.name,
                        "archived" to false,
                        "createdByUid" to uid,
                        "createdByUsername" to admin.username,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (enrollPlan != null) {
                    val regId = UUID.randomUUID().toString()
                    batch.set(
                        db.collection("picnic_participants").document(regId),
                        mapOf(
                            "picnicPlanId" to enrollPlan.id,
                            "picnicPlanName" to enrollPlan.name,
                            "participantId" to pId,
                            "participantName" to name,
                            "registrationDate" to cleanDate,
                            "amountPayable" to payable,
                            "amountPaid" to 0.0,
                            "remainingBalance" to payable,
                            "paymentStatus" to status.name,
                            "attendanceStatus" to AttendanceStatus.CONFIRMED.name,
                            "notes" to entry.notes.trim(),
                            "active" to true,
                            "createdByUid" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "PARTICIPANT_BULK_ADDED",
                entityType = "PARTICIPANT",
                entityId = enrollPlan?.id ?: "directory",
                summary = "Bulk added ${validEntries.size} participants",
                details = if (enrollPlan != null) "Enrolled in '${enrollPlan.name}'" else "Added to participant directory"
            )
            batch.commit().await()
            Result.success(validEntries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateParticipant(
        admin: AdminSession,
        participant: Participant
    ): Result<Unit> {
        val path = "participants/${participant.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            val cleanName = participant.fullName.trim()
            require(cleanName.length in 2..100) { "Full name must be 2–100 characters." }

            val regs = db.collection("picnic_participants")
                .whereEqualTo("participantId", participant.id).get().await()

            val batch = db.batch()
            batch.update(
                db.collection("participants").document(participant.id),
                mapOf(
                    "fullName" to cleanName,
                    "phone" to participant.phone.trim(),
                    "address" to participant.address.trim(),
                    "registrationDate" to participant.registrationDate.trim().ifBlank { todayString() },
                    "notes" to participant.notes.trim(),
                    "attendanceStatus" to participant.attendanceStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            regs.documents.forEach { doc ->
                batch.update(
                    doc.reference,
                    mapOf(
                        "participantName" to cleanName,
                        "attendanceStatus" to participant.attendanceStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "PARTICIPANT_UPDATED",
                entityType = "PARTICIPANT",
                entityId = participant.id,
                summary = "Updated participant '$cleanName'",
                details = "Updated profile details and attendance (${participant.attendanceStatusEnum.label})."
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateParticipantAttendance(
        admin: AdminSession,
        participantId: String,
        newStatus: AttendanceStatus
    ): Result<Unit> {
        val path = "participants/$participantId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            val regs = db.collection("picnic_participants")
                .whereEqualTo("participantId", participantId).get().await()

            val batch = db.batch()
            batch.update(
                db.collection("participants").document(participantId),
                mapOf(
                    "attendanceStatus" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            regs.documents.forEach { doc ->
                batch.update(
                    doc.reference,
                    mapOf(
                        "attendanceStatus" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "ATTENDANCE_UPDATED",
                entityType = "PARTICIPANT",
                entityId = participantId,
                summary = "Changed attendance to ${newStatus.label}",
                details = "Updated attendance status across directory and registrations"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun enrollParticipantInPlan(
        admin: AdminSession,
        participant: Participant,
        plan: PicnicPlan,
        amountPayable: Double,
        notes: String = "",
        attendanceStatus: AttendanceStatus = participant.attendanceStatusEnum,
        initialPaidAmount: Double = 0.0,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        paymentReference: String = ""
    ): Result<String> {
        val regId = UUID.randomUUID().toString()
        val path = "picnic_participants/$regId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            require(amountPayable >= 0.0) { "Amount payable cannot be negative." }
            require(initialPaidAmount >= 0.0) { "Initial paid amount cannot be negative." }
            val existing = db.collection("picnic_participants")
                .whereEqualTo("picnicPlanId", plan.id)
                .whereEqualTo("participantId", participant.id)
                .get().await()
            val activeDup = existing.documents.firstOrNull { (it.getBoolean("active") ?: true) }
            if (activeDup != null) {
                return Result.failure(IllegalStateException("${participant.fullName} is already enrolled in ${plan.name}."))
            }

            val payable = roundCents(amountPayable)
            val paid = roundCents(initialPaidAmount)
            val balance = roundCents(max(0.0, payable - paid))
            val status = computePaymentStatus(payable, paid)
            val batch = db.batch()
            batch.set(
                db.collection("picnic_participants").document(regId),
                mapOf(
                    "picnicPlanId" to plan.id,
                    "picnicPlanName" to plan.name,
                    "participantId" to participant.id,
                    "participantName" to participant.fullName,
                    "registrationDate" to todayString(),
                    "amountPayable" to payable,
                    "amountPaid" to paid,
                    "remainingBalance" to balance,
                    "paymentStatus" to status.name,
                    "attendanceStatus" to attendanceStatus.name,
                    "notes" to notes.trim(),
                    "active" to true,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            if (paid > 0.0) {
                val payId = UUID.randomUUID().toString()
                val txnCode = "TXN-" + System.currentTimeMillis().toString().takeLast(8) + "-" + (100..999).random()
                batch.set(
                    db.collection("payments").document(payId),
                    mapOf(
                        "transactionCode" to txnCode,
                        "picnicPlanId" to plan.id,
                        "picnicPlanName" to plan.name,
                        "participantId" to participant.id,
                        "participantName" to participant.fullName,
                        "registrationId" to regId,
                        "amount" to paid,
                        "paymentDate" to todayString(),
                        "method" to paymentMethod.name,
                        "reference" to paymentReference.trim(),
                        "description" to "Payment on enrollment",
                        "overpaymentAuthorized" to false,
                        "recordedByUid" to uid,
                        "recordedByUsername" to admin.username,
                        "voided" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "PARTICIPANT_ENROLLED",
                entityType = "PARTICIPANT",
                entityId = participant.id,
                summary = "Enrolled '${participant.fullName}' in '${plan.name}' (${attendanceStatus.label})",
                details = "Contribution payable: $payable, Paid: $paid"
            )
            batch.commit().await()
            Result.success(regId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRegistrationPayable(
        admin: AdminSession,
        registrationId: String,
        newPayable: Double
    ): Result<Unit> {
        val path = "picnic_participants/$registrationId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            require(newPayable >= 0.0) { "Amount payable cannot be negative." }
            val regRef = db.collection("picnic_participants").document(registrationId)
            val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())
            db.runTransaction { tx ->
                val snap = tx.get(regRef)
                val paid = (snap.getDouble("amountPaid") ?: 0.0)
                val pName = snap.getString("participantName") ?: "Participant"
                val planName = snap.getString("picnicPlanName") ?: "Picnic"
                val cleanPayable = roundCents(newPayable)
                val remaining = max(0.0, roundCents(cleanPayable - paid))
                val status = computePaymentStatus(cleanPayable, paid)
                tx.update(
                    regRef,
                    mapOf(
                        "amountPayable" to cleanPayable,
                        "remainingBalance" to remaining,
                        "paymentStatus" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    logRef,
                    logMap(
                        adminUid = uid,
                        adminUsername = admin.username,
                        actionType = "REGISTRATION_UPDATED",
                        entityType = "PARTICIPANT",
                        entityId = registrationId,
                        summary = "Updated payable for $pName in $planName",
                        details = "New payable: $cleanPayable, Balance: $remaining"
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteOrArchiveParticipant(admin: AdminSession, participant: Participant): Result<String> {
        val path = "participants/${participant.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PARTICIPANTS)
            val hasPayments = !db.collection("payments")
                .whereEqualTo("participantId", participant.id).limit(1).get().await().isEmpty
            val regs = db.collection("picnic_participants")
                .whereEqualTo("participantId", participant.id).get().await()

            val batch = db.batch()
            val msg: String
            if (hasPayments) {
                batch.update(
                    db.collection("participants").document(participant.id),
                    mapOf("archived" to true, "updatedAt" to FieldValue.serverTimestamp())
                )
                regs.documents.forEach { doc ->
                    batch.update(doc.reference, mapOf("active" to false, "updatedAt" to FieldValue.serverTimestamp()))
                }
                addLogToBatch(
                    batch = batch,
                    adminUid = uid,
                    adminUsername = admin.username,
                    actionType = "PARTICIPANT_ARCHIVED",
                    entityType = "PARTICIPANT",
                    entityId = participant.id,
                    summary = "Archived participant '${participant.fullName}'",
                    details = "Preserved historical payment records."
                )
                msg = "Participant archived to preserve historical payment transactions."
            } else {
                regs.documents.forEach { batch.delete(it.reference) }
                batch.delete(db.collection("participants").document(participant.id))
                addLogToBatch(
                    batch = batch,
                    adminUid = uid,
                    adminUsername = admin.username,
                    actionType = "PARTICIPANT_DELETED",
                    entityType = "PARTICIPANT",
                    entityId = participant.id,
                    summary = "Deleted participant '${participant.fullName}'",
                    details = "Removed participant with no payment records."
                )
                msg = "Participant deleted."
            }
            batch.commit().await()
            Result.success(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- PAYMENTS (ATOMIC TRANSACTIONS + FINANCIAL INVARIANTS) ---

    suspend fun recordPayment(
        admin: AdminSession,
        registration: PicnicParticipant,
        amount: Double,
        paymentDate: String,
        method: PaymentMethod,
        reference: String,
        description: String,
        overpaymentAuthorized: Boolean
    ): Result<Payment> {
        val paymentId = UUID.randomUUID().toString()
        val path = "payments/$paymentId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PAYMENTS)
            val cleanAmount = PicnicFinancialMath.validatePaymentAmount(amount)
            val cleanDate = paymentDate.trim().ifBlank { todayString() }
            val txnCode = generateTxnCode()

            val regRef = db.collection("picnic_participants").document(registration.id)
            val payRef = db.collection("payments").document(paymentId)
            val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())

            var persistedOverpaymentAuth = overpaymentAuthorized
            db.runTransaction { tx ->
                val regSnap = tx.get(regRef)
                if (!regSnap.exists()) throw IllegalStateException("Participant registration not found.")
                val payable = regSnap.getDouble("amountPayable") ?: 0.0
                val currentPaid = regSnap.getDouble("amountPaid") ?: 0.0
                val remainingBefore = max(0.0, roundCents(payable - currentPaid))
                val extraContribution = cleanAmount > remainingBefore + 0.009
                val resolvedOverpaymentAuth = overpaymentAuthorized || extraContribution
                persistedOverpaymentAuth = resolvedOverpaymentAuth

                val updated = PicnicFinancialMath.applyNewPayment(
                    payable = payable,
                    currentPaid = currentPaid,
                    paymentAmount = cleanAmount,
                    overpaymentAuthorized = resolvedOverpaymentAuth
                )
                val newPaid = updated.amountPaid
                val newRemaining = updated.remainingBalance
                val newStatus = updated.paymentStatus

                tx.set(
                    payRef,
                    mapOf(
                        "transactionCode" to txnCode,
                        "picnicPlanId" to registration.picnicPlanId,
                        "picnicPlanName" to registration.picnicPlanName,
                        "participantId" to registration.participantId,
                        "participantName" to registration.participantName,
                        "registrationId" to registration.id,
                        "amount" to cleanAmount,
                        "paymentDate" to cleanDate,
                        "method" to method.name,
                        "reference" to reference.trim(),
                        "description" to description.trim(),
                        "overpaymentAuthorized" to resolvedOverpaymentAuth,
                        "recordedByUid" to uid,
                        "recordedByUsername" to admin.username,
                        "voided" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    regRef,
                    mapOf(
                        "amountPaid" to newPaid,
                        "remainingBalance" to newRemaining,
                        "paymentStatus" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    logRef,
                    logMap(
                        adminUid = uid,
                        adminUsername = admin.username,
                        actionType = "PAYMENT_RECORDED",
                        entityType = "PAYMENT",
                        entityId = paymentId,
                        summary = "Recorded payment $txnCode (${registration.participantName}: $cleanAmount)",
                        details = "Plan: ${registration.picnicPlanName}, Method: ${method.label}, New balance: $newRemaining"
                    )
                )
            }.await()

            Result.success(
                Payment(
                    id = paymentId,
                    transactionCode = txnCode,
                    picnicPlanId = registration.picnicPlanId,
                    picnicPlanName = registration.picnicPlanName,
                    participantId = registration.participantId,
                    participantName = registration.participantName,
                    registrationId = registration.id,
                    amount = cleanAmount,
                    paymentDate = cleanDate,
                    method = method.name,
                    reference = reference.trim(),
                    description = description.trim(),
                    overpaymentAuthorized = persistedOverpaymentAuth,
                    recordedByUid = uid,
                    recordedByUsername = admin.username,
                    voided = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePayment(
        admin: AdminSession,
        existingPayment: Payment,
        newAmount: Double,
        newDate: String,
        newMethod: PaymentMethod,
        newReference: String,
        newDescription: String,
        overpaymentAuthorized: Boolean
    ): Result<Unit> {
        val path = "payments/${existingPayment.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PAYMENTS)
            val cleanAmount = PicnicFinancialMath.validatePaymentAmount(newAmount)
            val payRef = db.collection("payments").document(existingPayment.id)
            val regRef = db.collection("picnic_participants").document(existingPayment.registrationId)
            val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())

            db.runTransaction { tx ->
                val paySnap = tx.get(payRef)
                val regSnap = tx.get(regRef)
                val oldAmount = paySnap.getDouble("amount") ?: existingPayment.amount
                val payable = regSnap.getDouble("amountPayable") ?: 0.0
                val currentPaid = regSnap.getDouble("amountPaid") ?: 0.0
                val paidWithoutOld = max(0.0, roundCents(currentPaid - oldAmount))
                val maxBeforeExtra = max(0.0, roundCents(payable - paidWithoutOld))
                val resolvedOverpaymentAuth = overpaymentAuthorized || (cleanAmount > maxBeforeExtra + 0.009)
                val updated = PicnicFinancialMath.applyEditedPayment(
                    payable = payable,
                    currentPaid = currentPaid,
                    oldAmount = oldAmount,
                    newAmount = cleanAmount,
                    overpaymentAuthorized = resolvedOverpaymentAuth
                )
                val newPaid = updated.amountPaid
                val newRemaining = updated.remainingBalance
                val newStatus = updated.paymentStatus

                tx.update(
                    payRef,
                    mapOf(
                        "amount" to cleanAmount,
                        "paymentDate" to newDate.trim().ifBlank { existingPayment.paymentDate },
                        "method" to newMethod.name,
                        "reference" to newReference.trim(),
                        "description" to newDescription.trim(),
                        "overpaymentAuthorized" to resolvedOverpaymentAuth,
                        "recordedByUid" to uid,
                        "recordedByUsername" to admin.username,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    regRef,
                    mapOf(
                        "amountPaid" to newPaid,
                        "remainingBalance" to newRemaining,
                        "paymentStatus" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    logRef,
                    logMap(
                        adminUid = uid,
                        adminUsername = admin.username,
                        actionType = "PAYMENT_UPDATED",
                        entityType = "PAYMENT",
                        entityId = existingPayment.id,
                        summary = "Edited payment ${existingPayment.transactionCode} (${existingPayment.participantName})",
                        details = "Amount changed $oldAmount -> $cleanAmount; New balance: $newRemaining"
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePayment(admin: AdminSession, payment: Payment): Result<Unit> {
        val path = "payments/${payment.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_PAYMENTS)
            val payRef = db.collection("payments").document(payment.id)
            val regRef = db.collection("picnic_participants").document(payment.registrationId)
            val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())

            db.runTransaction { tx ->
                val paySnap = tx.get(payRef)
                val regSnap = tx.get(regRef)
                val oldAmount = paySnap.getDouble("amount") ?: payment.amount
                if (regSnap.exists()) {
                    val payable = regSnap.getDouble("amountPayable") ?: 0.0
                    val currentPaid = regSnap.getDouble("amountPaid") ?: 0.0
                    val updated = PicnicFinancialMath.applyDeletedPayment(
                        payable = payable,
                        currentPaid = currentPaid,
                        deletedAmount = oldAmount
                    )
                    val newPaid = updated.amountPaid
                    val newRemaining = updated.remainingBalance
                    val newStatus = updated.paymentStatus
                    tx.update(
                        regRef,
                        mapOf(
                            "amountPaid" to newPaid,
                            "remainingBalance" to newRemaining,
                            "paymentStatus" to newStatus.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.delete(payRef)
                tx.set(
                    logRef,
                    logMap(
                        adminUid = uid,
                        adminUsername = admin.username,
                        actionType = "PAYMENT_DELETED",
                        entityType = "PAYMENT",
                        entityId = payment.id,
                        summary = "Deleted payment ${payment.transactionCode} (${payment.participantName}: $oldAmount)",
                        details = "Recalculated registration balance for ${payment.picnicPlanName}"
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- EXPENSES CRUD ---

    suspend fun saveExpense(admin: AdminSession, expense: Expense): Result<String> {
        val isCreate = expense.id.isBlank()
        val expenseId = if (isCreate) UUID.randomUUID().toString() else expense.id
        val path = "expenses/$expenseId"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_EXPENSES)
            val cleanTitle = expense.title.trim()
            val cleanAmount = roundCents(expense.amount)
            require(cleanTitle.length in 2..120) { "Expense title must be 2–120 characters." }
            require(cleanAmount > 0.0) { "Expense amount must be greater than zero." }
            require(expense.picnicPlanId.isNotBlank()) { "Select an associated picnic plan." }

            val batch = db.batch()
            val ref = db.collection("expenses").document(expenseId)
            if (isCreate) {
                batch.set(
                    ref,
                    mapOf(
                        "title" to cleanTitle,
                        "category" to expense.categoryEnum.name,
                        "amount" to cleanAmount,
                        "expenseDate" to expense.expenseDate.trim().ifBlank { todayString() },
                        "paidTo" to expense.paidTo.trim(),
                        "description" to expense.description.trim(),
                        "picnicPlanId" to expense.picnicPlanId,
                        "picnicPlanName" to expense.picnicPlanName,
                        "addedByUid" to uid,
                        "addedByUsername" to admin.username,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    ref,
                    mapOf(
                        "title" to cleanTitle,
                        "category" to expense.categoryEnum.name,
                        "amount" to cleanAmount,
                        "expenseDate" to expense.expenseDate.trim().ifBlank { todayString() },
                        "paidTo" to expense.paidTo.trim(),
                        "description" to expense.description.trim(),
                        "picnicPlanId" to expense.picnicPlanId,
                        "picnicPlanName" to expense.picnicPlanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = if (isCreate) "EXPENSE_ADDED" else "EXPENSE_UPDATED",
                entityType = "EXPENSE",
                entityId = expenseId,
                summary = "${if (isCreate) "Added" else "Updated"} expense '$cleanTitle' ($cleanAmount)",
                details = "Category: ${expense.categoryEnum.label}, Plan: ${expense.picnicPlanName}"
            )
            batch.commit().await()
            Result.success(expenseId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(admin: AdminSession, expense: Expense): Result<Unit> {
        val path = "expenses/${expense.id}"
        return try {
            val uid = requireUserId()
            requirePermission(admin, AdminPermission.MANAGE_EXPENSES)
            val batch = db.batch()
            batch.delete(db.collection("expenses").document(expense.id))
            addLogToBatch(
                batch = batch,
                adminUid = uid,
                adminUsername = admin.username,
                actionType = "EXPENSE_DELETED",
                entityType = "EXPENSE",
                entityId = expense.id,
                summary = "Deleted expense '${expense.title}' (${expense.amount})",
                details = "Plan: ${expense.picnicPlanName}, Category: ${expense.categoryEnum.label}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun addLogToBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        adminUid: String,
        adminUsername: String,
        actionType: String,
        entityType: String,
        entityId: String,
        summary: String,
        details: String
    ) {
        val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())
        batch.set(
            logRef,
            logMap(adminUid, adminUsername, actionType, entityType, entityId, summary, details)
        )
    }

    private fun logMap(
        adminUid: String,
        adminUsername: String,
        actionType: String,
        entityType: String,
        entityId: String,
        summary: String,
        details: String
    ): Map<String, Any> = mapOf(
        "adminUid" to adminUid,
        "adminUsername" to adminUsername,
        "actorUsername" to adminUsername,
        "actionType" to actionType,
        "entityType" to entityType,
        "entityId" to entityId,
        "summary" to summary.take(200),
        "details" to details.take(500),
        "clientInfo" to AdminAuthRepository.currentClientLabel().take(120),
        "result" to "SUCCESS",
        "createdAt" to FieldValue.serverTimestamp()
    )
}
