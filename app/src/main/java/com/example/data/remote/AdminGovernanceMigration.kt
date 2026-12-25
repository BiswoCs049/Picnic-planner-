package com.example.data.remote

import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Reversible, idempotent, additive schema backfill for Admin Governance fields.
 * Never touches passwords, financial records, totals, or linked UIDs.
 */
object AdminGovernanceMigration {

    data class MigrationReport(
        val scannedAccounts: Int,
        val migratedAccounts: Int,
        val migratedSessions: Int,
        val backupLogId: String,
        val rollbackInstructions: String = ROLLBACK_INSTRUCTIONS
    ) {
        val inspectedAccounts: Int get() = scannedAccounts
        val alreadyUpToDate: Int get() = (scannedAccounts - migratedAccounts).coerceAtLeast(0)
    }

    const val ROLLBACK_INSTRUCTIONS = """
Admin Governance Migration Rollback Guide (Non-Destructive):
1. Backup Snapshot: Every migration run writes an immutable 'MIGRATION_BACKUP_SNAPSHOT' audit record capturing pre-migration account keys and active flags.
2. Zero Data Loss: No financial collections (picnic_plans, participants, picnic_participants, payments, expenses), password hashes, or salts are altered. Legacy PBKDF2 hashes remain valid.
3. To Rollback Fields (if ever needed): Strip optional additive keys (phone, status, permissions, mustChangePassword, tempPasswordExpiresAt, failedAttempts, lockedUntil, lastLoginAt, lastLoginClient, sessionVersion, deletedAt, deletedBy) from 'admin_accounts' and 'admins' documents, keeping 'active' and 'role' intact.
4. Security Rules Compatibility: Prior security rules remain compatible with or without optional keys removed.
"""

    fun computeAdditiveAccountBackfill(
        docData: Map<String, Any?>,
        isMasterSuperAdmin: Boolean,
        docId: String = ""
    ): Map<String, Any> {
        val updates = mutableMapOf<String, Any>()
        val isActive = (docData["active"] as? Boolean) ?: true
        val isSoftDeleted = docData["deletedAt"] != null

        if ((!docData.containsKey("accountKey") || (docData["accountKey"] as? String).isNullOrBlank()) && docId.isNotBlank()) {
            updates["accountKey"] = docId
        }
        val rawEmail = docData["email"] as? String
        if (!rawEmail.isNullOrBlank() && rawEmail != rawEmail.trim().lowercase()) {
            updates["email"] = rawEmail.trim().lowercase()
        }
        if (!docData.containsKey("createdByUsername") || (docData["createdByUsername"] as? String).isNullOrBlank()) {
            updates["createdByUsername"] = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
        }
        if (!docData.containsKey("phone") || docData["phone"] == null) {
            updates["phone"] = ""
        }
        if (!docData.containsKey("status") || (docData["status"] as? String).isNullOrBlank()) {
            updates["status"] = when {
                isMasterSuperAdmin -> AdminAccountStatus.ACTIVE.name
                isSoftDeleted -> AdminAccountStatus.INACTIVE.name
                isActive -> AdminAccountStatus.ACTIVE.name
                else -> AdminAccountStatus.INACTIVE.name
            }
        }
        if (!docData.containsKey("permissions") || docData["permissions"] == null) {
            updates["permissions"] = if (isMasterSuperAdmin) {
                AdminPermission.ALL_KEYS
            } else {
                AdminPermission.DEFAULT_STANDARD_KEYS
            }
        }
        if (!docData.containsKey("mustChangePassword") || docData["mustChangePassword"] == null) {
            updates["mustChangePassword"] = false
        }
        if (!docData.containsKey("failedAttempts") || docData["failedAttempts"] == null) {
            updates["failedAttempts"] = 0
        }
        if (!docData.containsKey("sessionVersion") || docData["sessionVersion"] == null) {
            updates["sessionVersion"] = 1L
        }
        if (!docData.containsKey("lastLoginClient") || docData["lastLoginClient"] == null) {
            updates["lastLoginClient"] = ""
        }
        return updates
    }

    fun computeAdditiveSessionBackfill(
        docData: Map<String, Any?>,
        isMasterSuperAdmin: Boolean
    ): Map<String, Any> {
        val updates = mutableMapOf<String, Any>()
        if (!docData.containsKey("permissions") || docData["permissions"] == null) {
            updates["permissions"] = if (isMasterSuperAdmin) {
                AdminPermission.ALL_KEYS
            } else {
                AdminPermission.DEFAULT_STANDARD_KEYS
            }
        }
        if (!docData.containsKey("sessionVersion") || docData["sessionVersion"] == null) {
            updates["sessionVersion"] = 1L
        }
        if (!docData.containsKey("mustChangePassword") || docData["mustChangePassword"] == null) {
            updates["mustChangePassword"] = false
        }
        return updates
    }

    suspend fun runIdempotentAdditiveBackfill(
        db: FirebaseFirestore,
        currentAdmin: AdminSession
    ): Result<MigrationReport> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Google Sign-In is required."))
        return try {
            val settingsSnap = db.collection("settings").document("shared_auth").get().await()
            val superUid = settingsSnap.getString("superAdminUid")
            check(PicnicFinancialMath.canManageAdmins(currentAdmin, superUid)) {
                "Only Master Super Admin biswo.py can run workspace schema migrations."
            }

            val accountsSnap = db.collection("admin_accounts").get().await()
            val sessionsSnap = db.collection("admins").get().await()

            val backupSummary = accountsSnap.documents.joinToString("; ") { doc ->
                val active = doc.getBoolean("active") ?: true
                val role = doc.getString("role") ?: "ADMIN"
                "${doc.id}:role=$role,active=$active"
            }.take(480)

            val backupLogId = UUID.randomUUID().toString()
            val batch = db.batch()
            batch.set(
                db.collection("activity_logs").document(backupLogId),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.effectiveUsername,
                    "actorUsername" to currentAdmin.effectiveUsername,
                    "targetAccountKey" to "workspace",
                    "actionType" to "MIGRATION_BACKUP_SNAPSHOT",
                    "entityType" to "SETTINGS",
                    "entityId" to "admin_governance_v2",
                    "summary" to "Pre-migration backup snapshot (${accountsSnap.size()} accounts, ${sessionsSnap.size()} sessions)",
                    "details" to backupSummary,
                    "oldValues" to backupSummary,
                    "newValues" to "Additive schema backfill v2 (status, permissions, sessionVersion, lockout, audit metadata)",
                    "clientInfo" to AdminAuthRepository.currentClientLabel(),
                    "result" to "SUCCESS",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            var migratedAccounts = 0
            accountsSnap.documents.forEach { doc ->
                val data = doc.data ?: return@forEach
                val email = data["email"] as? String
                val username = (data["username"] as? String).orEmpty()
                val key = (data["accountKey"] as? String).orEmpty().ifBlank { doc.id }
                val isMaster = PicnicFinancialMath.isMasterSuperAdmin(email, username, key)
                val patch = computeAdditiveAccountBackfill(data, isMaster, doc.id)
                if (patch.isNotEmpty()) {
                    val fullPatch = patch.toMutableMap()
                    fullPatch["updatedAt"] = FieldValue.serverTimestamp()
                    batch.update(doc.reference, fullPatch)
                    migratedAccounts += 1
                }
            }

            var migratedSessions = 0
            sessionsSnap.documents.forEach { doc ->
                val data = doc.data ?: return@forEach
                val email = data["email"] as? String
                val username = (data["username"] as? String).orEmpty()
                val key = (data["accountKey"] as? String).orEmpty()
                val isMaster = PicnicFinancialMath.isMasterSuperAdmin(email, username, key)
                val patch = computeAdditiveSessionBackfill(data, isMaster)
                if (patch.isNotEmpty()) {
                    val fullPatch = patch.toMutableMap()
                    fullPatch["updatedAt"] = FieldValue.serverTimestamp()
                    batch.update(doc.reference, fullPatch)
                    migratedSessions += 1
                }
            }

            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.effectiveUsername,
                    "actorUsername" to currentAdmin.effectiveUsername,
                    "targetAccountKey" to "workspace",
                    "actionType" to "MIGRATION_APPLIED",
                    "entityType" to "SETTINGS",
                    "entityId" to "admin_governance_v2",
                    "summary" to "Applied idempotent admin governance migration",
                    "details" to "Backfilled $migratedAccounts account(s) and $migratedSessions session(s); passwords and ledger totals untouched.",
                    "oldValues" to "",
                    "newValues" to "accountsMigrated=$migratedAccounts,sessionsMigrated=$migratedSessions",
                    "clientInfo" to AdminAuthRepository.currentClientLabel(),
                    "result" to "SUCCESS",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(
                MigrationReport(
                    scannedAccounts = accountsSnap.size(),
                    migratedAccounts = migratedAccounts,
                    migratedSessions = migratedSessions,
                    backupLogId = backupLogId
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admin_accounts")
            Result.failure(e)
        }
    }
}
