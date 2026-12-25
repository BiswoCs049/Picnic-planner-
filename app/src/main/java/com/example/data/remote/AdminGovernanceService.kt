package com.example.data.remote

import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.TemporaryPasswordResult
import com.example.data.security.PasswordHasher
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.UUID

/**
 * Super Admin (biswo.py) governance operations for normal admin accounts:
 * approve/reject, lifecycle status, password reset, one-time temp password,
 * granular permissions, account unlock, soft delete, and audit logging.
 */
internal class AdminGovernanceService(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google before continuing.")

    private suspend fun requireMasterSuperAdmin(currentAdmin: AdminSession) {
        val settingsSnap = db.collection("settings").document("shared_auth").get().await()
        val superUid = settingsSnap.getString("superAdminUid")
        check(PicnicFinancialMath.canManageAdmins(currentAdmin, superUid)) {
            "403 Forbidden: Only Master Super Admin (biswo.py) can perform admin governance actions."
        }
    }

    private fun guardTargetNotMaster(target: AdminAccount, action: String) {
        val key = target.accountKey.ifBlank { target.id }
        require(!PicnicFinancialMath.isMasterSuperAdmin(target.email, target.username, key)) {
            "Safety rule: Master Super Admin biswo.py cannot be $action."
        }
    }

    suspend fun verifySuperAdminPasswordAndAudit(
        currentAdmin: AdminSession,
        candidatePassword: String,
        actionLabel: String,
        targetKey: String
    ): Result<Unit> {
        val uid = requireUid()
        if (candidatePassword.isBlank()) {
            logAuditEvent(
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = targetKey,
                actionType = "HIGH_RISK_CONFIRM_FAILED",
                entityId = targetKey,
                summary = "Denied high-risk action ($actionLabel) on '$targetKey'",
                details = "Missing Super Admin password confirmation.",
                result = "DENIED"
            )
            return Result.failure(IllegalArgumentException("Enter Super Admin password to confirm."))
        }
        val biswoSnap = resolveMasterBiswoDocument(db, currentAdmin.accountKey)
            ?: return Result.failure(IllegalStateException("Super Admin credential record not found."))
        val account = runCatching {
            biswoSnap.toObject(
                AdminAccount::class.java,
                com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        }.getOrNull() ?: AdminAccountListBuilder.parseAdminAccountFromMap(biswoSnap.id, biswoSnap.data ?: emptyMap())

        val passwordValid = withContext(Dispatchers.Default) {
            PasswordHasher.verifySecret(candidatePassword, account.passwordHash, account.passwordSalt)
        }
        if (!passwordValid) {
            logAuditEvent(
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = targetKey,
                actionType = "HIGH_RISK_CONFIRM_FAILED",
                entityId = targetKey,
                summary = "Denied high-risk action ($actionLabel) on '$targetKey'",
                details = "Invalid Super Admin password confirmation.",
                result = "DENIED"
            )
            return Result.failure(IllegalArgumentException("Super Admin password confirmation is incorrect."))
        }

        if (PasswordHasher.needsRehash(account.passwordHash)) {
            val upgraded = withContext(Dispatchers.Default) { PasswordHasher.hashSecret(candidatePassword) }
            biswoSnap.reference.update(
                mapOf(
                    "passwordHash" to upgraded.hash,
                    "passwordSalt" to upgraded.salt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        return Result.success(Unit)
    }

    suspend fun approvePendingAdmin(
        currentAdmin: AdminSession,
        target: AdminAccount,
        permissions: List<String> = AdminPermission.DEFAULT_STANDARD_KEYS
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            guardTargetNotMaster(target, "re-approved")
            require(!target.isSoftDeleted) { "Cannot approve a soft-deleted account." }

            val normalizedPerms = AdminPermission.normalizeList(permissions, isSuperAdmin = false)
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "active" to true,
                    "status" to AdminAccountStatus.ACTIVE.name,
                    "permissions" to normalizedPerms,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (target.linkedUid.isNotBlank()) {
                val linkedRef = db.collection("admins").document(target.linkedUid)
                val snap = linkedRef.get().await()
                if (snap.exists()) {
                    batch.update(
                        linkedRef,
                        mapOf(
                            "permissions" to normalizedPerms,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "ADMIN_APPROVED",
                entityId = docKey,
                summary = "Approved admin registration '${target.username}'",
                details = "Granted ${normalizedPerms.size} standard permissions.",
                oldValues = "status=${target.statusEnum.name}",
                newValues = "status=ACTIVE,permissions=${normalizedPerms.joinToString(",")}"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun rejectPendingAdmin(
        currentAdmin: AdminSession,
        target: AdminAccount,
        reason: String = ""
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            guardTargetNotMaster(target, "rejected")

            val nextVersion = target.sessionVersion + 1L
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "active" to false,
                    "status" to AdminAccountStatus.REJECTED.name,
                    "sessionVersion" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            revokeLinkedSessionsInBatch(batch, target.linkedUid, docKey, uid)
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "ADMIN_REJECTED",
                entityId = docKey,
                summary = "Rejected admin request '${target.username}'",
                details = reason.trim().ifBlank { "Rejected by Master Super Admin biswo.py." },
                oldValues = "status=${target.statusEnum.name}",
                newValues = "status=REJECTED,active=false"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun setLifecycleStatus(
        currentAdmin: AdminSession,
        target: AdminAccount,
        newStatus: AdminAccountStatus
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            require(target.linkedUid != uid) { "You cannot modify your own Super Admin status here." }
            guardTargetNotMaster(target, "deactivated, suspended, or edited")
            require(newStatus in listOf(AdminAccountStatus.ACTIVE, AdminAccountStatus.INACTIVE, AdminAccountStatus.SUSPENDED)) {
                "Unsupported lifecycle status transition: ${newStatus.label}."
            }
            require(!target.isSoftDeleted) { "Cannot reactivate a soft-deleted account." }

            val isActive = newStatus == AdminAccountStatus.ACTIVE
            val nextVersion = if (isActive) target.sessionVersion else target.sessionVersion + 1L
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "active" to isActive,
                    "status" to newStatus.name,
                    "sessionVersion" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!isActive) {
                revokeLinkedSessionsInBatch(batch, target.linkedUid, docKey, uid)
            } else if (target.linkedUid.isNotBlank()) {
                val linkedRef = db.collection("admins").document(target.linkedUid)
                val linkedSnap = linkedRef.get().await()
                val sessionData = mapOf(
                    "uid" to target.linkedUid,
                    "accountKey" to docKey,
                    "username" to target.username,
                    "displayName" to target.displayName,
                    "email" to target.email,
                    "role" to AdminRole.ADMIN.name,
                    "permissions" to target.effectivePermissions,
                    "sessionVersion" to nextVersion,
                    "mustChangePassword" to target.mustChangePassword,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!linkedSnap.exists()) {
                    val createData = sessionData.toMutableMap()
                    createData["createdAt"] = FieldValue.serverTimestamp()
                    batch.set(linkedRef, createData)
                } else {
                    batch.update(linkedRef, sessionData)
                }
            }

            val actionType = when (newStatus) {
                AdminAccountStatus.ACTIVE -> "ADMIN_ACTIVATED"
                AdminAccountStatus.SUSPENDED -> "ADMIN_SUSPENDED"
                else -> "ADMIN_DEACTIVATED"
            }
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = actionType,
                entityId = docKey,
                summary = "${newStatus.label} admin '${target.username}'",
                details = "Session version: $nextVersion; active=$isActive",
                oldValues = "status=${target.statusEnum.name},active=${target.active}",
                newValues = "status=${newStatus.name},active=$isActive"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun resetPassword(
        currentAdmin: AdminSession,
        target: AdminAccount,
        newPassword: String,
        superAdminPassword: String
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            guardTargetNotMaster(target, "password-reset via dashboard")
            val strengthErr = PasswordHasher.validateStrongPassword(newPassword)
            require(strengthErr == null) { strengthErr ?: "Weak password." }
            verifySuperAdminPasswordAndAudit(currentAdmin, superAdminPassword, "reset_password", docKey).getOrThrow()

            val hashed = withContext(Dispatchers.Default) { PasswordHasher.hashSecret(newPassword) }
            val nextVersion = target.sessionVersion + 1L
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "mustChangePassword" to false,
                    "tempPasswordExpiresAt" to FieldValue.delete(),
                    "failedAttempts" to 0,
                    "lockedUntil" to FieldValue.delete(),
                    "sessionVersion" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            revokeLinkedSessionsInBatch(batch, target.linkedUid, docKey, uid)
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "ADMIN_PASSWORD_RESET",
                entityId = docKey,
                summary = "Reset password for '${target.username}' and invalidated active sessions",
                details = "Hashed with Argon2id; sessions bumped to v$nextVersion.",
                oldValues = "sessionVersion=${target.sessionVersion}",
                newValues = "sessionVersion=$nextVersion,passwordUpdated=true"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun generateTemporaryPassword(
        currentAdmin: AdminSession,
        target: AdminAccount,
        superAdminPassword: String
    ): Result<TemporaryPasswordResult> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            guardTargetNotMaster(target, "issued a temporary password")
            require(!target.isSoftDeleted) { "Cannot issue temporary password for deleted account." }
            verifySuperAdminPasswordAndAudit(currentAdmin, superAdminPassword, "generate_temp_password", docKey).getOrThrow()

            val tempPass = PasswordHasher.generateTemporaryPassword(16)
            val hashed = withContext(Dispatchers.Default) { PasswordHasher.hashSecret(tempPass) }
            val expiresAtMillis = System.currentTimeMillis() + TEMP_PASSWORD_TTL_MILLIS
            val nextVersion = target.sessionVersion + 1L

            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "mustChangePassword" to true,
                    "tempPasswordExpiresAt" to Timestamp(Date(expiresAtMillis)),
                    "failedAttempts" to 0,
                    "lockedUntil" to FieldValue.delete(),
                    "active" to true,
                    "status" to AdminAccountStatus.ACTIVE.name,
                    "sessionVersion" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            revokeLinkedSessionsInBatch(batch, target.linkedUid, docKey, uid)
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "TEMP_PASSWORD_GENERATED",
                entityId = docKey,
                summary = "Generated one-time 24h temporary password for '${target.username}'",
                details = "Forced password change enabled; prior sessions revoked (v$nextVersion).",
                oldValues = "mustChangePassword=${target.mustChangePassword}",
                newValues = "mustChangePassword=true,expiresIn=24h,sessionVersion=$nextVersion"
            )
            batch.commit().await()
            Result.success(
                TemporaryPasswordResult(
                    accountKey = docKey,
                    username = target.username,
                    temporaryPassword = tempPass,
                    expiresAtMillis = expiresAtMillis
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun updatePermissions(
        currentAdmin: AdminSession,
        target: AdminAccount,
        newPermissions: List<String>,
        superAdminPassword: String
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            guardTargetNotMaster(target, "permission-edited")
            verifySuperAdminPasswordAndAudit(currentAdmin, superAdminPassword, "edit_permissions", docKey).getOrThrow()

            val oldPerms = target.effectivePermissions
            val normalizedPerms = AdminPermission.normalizeList(newPermissions, isSuperAdmin = false)
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "permissions" to normalizedPerms,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (target.linkedUid.isNotBlank()) {
                val linkedRef = db.collection("admins").document(target.linkedUid)
                val linkedSnap = linkedRef.get().await()
                if (linkedSnap.exists()) {
                    batch.update(
                        linkedRef,
                        mapOf(
                            "permissions" to normalizedPerms,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "ADMIN_PERMISSIONS_UPDATED",
                entityId = docKey,
                summary = "Updated permissions for '${target.username}' (${normalizedPerms.size} enabled)",
                details = "Permissions enforced in repository & Firestore rules.",
                oldValues = oldPerms.joinToString(","),
                newValues = normalizedPerms.joinToString(",")
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun softDeleteAdmin(
        currentAdmin: AdminSession,
        target: AdminAccount,
        superAdminPassword: String?
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            require(target.linkedUid != uid) { "You cannot delete your own active Super Admin account." }
            guardTargetNotMaster(target, "deleted")
            if (superAdminPassword != null) {
                verifySuperAdminPasswordAndAudit(currentAdmin, superAdminPassword, "soft_delete_admin", docKey).getOrThrow()
            }

            val nextVersion = target.sessionVersion + 1L
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "active" to false,
                    "status" to AdminAccountStatus.INACTIVE.name,
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "deletedBy" to currentAdmin.effectiveUsername,
                    "sessionVersion" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            revokeLinkedSessionsInBatch(batch, target.linkedUid, docKey, uid)
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "ADMIN_DELETED",
                entityId = docKey,
                summary = "Soft-deleted admin account '${target.username}'",
                details = "Sessions invalidated (v$nextVersion); audit logs and historical picnic/payment/expense records preserved.",
                oldValues = "status=${target.statusEnum.name},active=${target.active}",
                newValues = "status=INACTIVE,active=false,deletedAt=SERVER_TIMESTAMP"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    suspend fun unlockAdminAccount(
        currentAdmin: AdminSession,
        target: AdminAccount
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        return try {
            val uid = requireUid()
            requireMasterSuperAdmin(currentAdmin)
            guardTargetNotMaster(target, "unlocked")

            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "failedAttempts" to 0,
                    "lockedUntil" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            addAuditToBatch(
                batch = batch,
                actorUid = uid,
                actorUsername = currentAdmin.effectiveUsername,
                targetAccountKey = docKey,
                actionType = "ADMIN_UNLOCKED",
                entityId = docKey,
                summary = "Unlocked login lockout for '${target.username}'",
                details = "Cleared failed login attempts counter.",
                oldValues = "failedAttempts=${target.failedAttempts}",
                newValues = "failedAttempts=0,lockedUntil=null"
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_accounts/$docKey")
            Result.failure(e)
        }
    }

    private suspend fun revokeLinkedSessionsInBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        linkedUid: String,
        accountKey: String,
        actorUid: String
    ) {
        val handledIds = mutableSetOf<String>()
        if (linkedUid.isNotBlank() && linkedUid != actorUid) {
            val snap = db.collection("admins").document(linkedUid).get().await()
            if (snap.exists()) {
                batch.delete(snap.reference)
                handledIds.add(snap.id)
            }
        }
        val matchingAdmins = db.collection("admins").whereEqualTo("accountKey", accountKey).get().await()
        matchingAdmins.documents.forEach { doc ->
            if (doc.id != actorUid && handledIds.add(doc.id)) {
                batch.delete(doc.reference)
            }
        }
    }

    private suspend fun logAuditEvent(
        actorUid: String,
        actorUsername: String,
        targetAccountKey: String,
        actionType: String,
        entityId: String,
        summary: String,
        details: String,
        oldValues: String = "",
        newValues: String = "",
        result: String = "SUCCESS"
    ) {
        try {
            db.collection("activity_logs").document(UUID.randomUUID().toString()).set(
                auditPayload(
                    actorUid = actorUid,
                    actorUsername = actorUsername,
                    targetAccountKey = targetAccountKey,
                    actionType = actionType,
                    entityId = entityId,
                    summary = summary,
                    details = details,
                    oldValues = oldValues,
                    newValues = newValues,
                    result = result
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Best-effort audit write on denied attempt
        }
    }

    companion object {
        const val TEMP_PASSWORD_TTL_MILLIS = 24L * 60L * 60L * 1000L

        suspend fun resolveMasterBiswoDocument(
            db: FirebaseFirestore,
            preferredKey: String = ""
        ): com.google.firebase.firestore.DocumentSnapshot? {
            val candidates = linkedSetOf(
                preferredKey.trim(),
                PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
                "biswo_py",
                "biswopy",
                PicnicFinancialMath.MASTER_SUPER_ADMIN_ALIAS
            ).filter { it.isNotBlank() }

            for (key in candidates) {
                val snap = runCatching { db.collection("admin_accounts").document(key).get().await() }.getOrNull()
                if (snap != null && snap.exists()) {
                    val data = snap.data.orEmpty()
                    val email = (data["email"] as? String).orEmpty()
                    val username = (data["username"] as? String).orEmpty()
                    if (PicnicFinancialMath.isMasterSuperAdmin(email, username, snap.id)) {
                        return snap
                    }
                }
            }

            val byEmail = runCatching {
                db.collection("admin_accounts")
                    .whereEqualTo("email", PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL)
                    .limit(5)
                    .get()
                    .await()
            }.getOrNull()
            val emailHit = byEmail?.documents?.firstOrNull { it.exists() }
            if (emailHit != null) return emailHit

            val byUsername = runCatching {
                db.collection("admin_accounts")
                    .whereEqualTo("username", PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME)
                    .limit(5)
                    .get()
                    .await()
            }.getOrNull()
            return byUsername?.documents?.firstOrNull { it.exists() }
        }

        fun auditPayload(
            actorUid: String,
            actorUsername: String,
            targetAccountKey: String,
            actionType: String,
            entityId: String,
            summary: String,
            details: String,
            oldValues: String = "",
            newValues: String = "",
            result: String = "SUCCESS"
        ): Map<String, Any> = mapOf(
            "adminUid" to actorUid,
            "adminUsername" to actorUsername.ifBlank { "system" }.take(40),
            "actorUsername" to actorUsername.ifBlank { "system" }.take(40),
            "targetAccountKey" to targetAccountKey.take(60),
            "actionType" to actionType.take(50),
            "entityType" to "ADMIN",
            "entityId" to entityId.take(128),
            "summary" to summary.take(200),
            "details" to details.take(500),
            "oldValues" to oldValues.take(500),
            "newValues" to newValues.take(500),
            "clientInfo" to AdminAuthRepository.currentClientLabel().take(120),
            "result" to result.take(20),
            "createdAt" to FieldValue.serverTimestamp()
        )
    }

    private fun addAuditToBatch(
        batch: com.google.firebase.firestore.WriteBatch,
        actorUid: String,
        actorUsername: String,
        targetAccountKey: String,
        actionType: String,
        entityId: String,
        summary: String,
        details: String,
        oldValues: String = "",
        newValues: String = "",
        result: String = "SUCCESS"
    ) {
        batch.set(
            db.collection("activity_logs").document(UUID.randomUUID().toString()),
            auditPayload(
                actorUid = actorUid,
                actorUsername = actorUsername,
                targetAccountKey = targetAccountKey,
                actionType = actionType,
                entityId = entityId,
                summary = summary,
                details = details,
                oldValues = oldValues,
                newValues = newValues,
                result = result
            )
        )
    }
}
