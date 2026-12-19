package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.model.AdminAccount
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.SharedAuthSettings
import com.example.data.model.WorkspaceAuthStatus
import com.example.data.security.PasswordHasher
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AdminAuthRepository(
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
            ?: throw IllegalStateException("Please sign in with Google before continuing.")

    private fun normalizeAccountKey(username: String): String =
        PicnicFinancialMath.normalizeAccountKey(username)

    suspend fun checkWorkspaceStatus(): Result<WorkspaceAuthStatus> {
        val path = "settings/shared_auth"
        return try {
            val uid = requireUserId()
            val settingsSnap = db.collection("settings").document("shared_auth").get().await()
            if (!settingsSnap.exists()) {
                return Result.success(
                    WorkspaceAuthStatus(
                        isWorkspaceInitialized = false,
                        workspaceName = "Picnic Planner",
                        activeAdminSession = null
                    )
                )
            }
            val settings = settingsSnap.toObject(
                SharedAuthSettings::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            val adminSnap = db.collection("admins").document(uid).get().await()
            val adminSession = if (adminSnap.exists()) {
                adminSnap.toObject(
                    AdminSession::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(
                WorkspaceAuthStatus(
                    isWorkspaceInitialized = true,
                    workspaceName = settings?.workspaceName ?: "Picnic Planner",
                    activeAdminSession = adminSession
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun ensureDownloaderAccess(): Result<AdminSession> {
        val path = "admins"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in with Google before continuing.")
            val uid = user.uid
            val email = (user.email ?: "").trim().lowercase()
            val isBiswo = PicnicFinancialMath.isMasterSuperAdminEmail(email)

            val settingsRef = db.collection("settings").document("shared_auth")
            val settingsSnap = settingsRef.get().await()
            val settings = if (settingsSnap.exists()) {
                settingsSnap.toObject(
                    SharedAuthSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }

            val existingAdminSnap = db.collection("admins").document(uid).get().await()
            if (existingAdminSnap.exists()) {
                val session = existingAdminSnap.toObject(
                    AdminSession::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (session != null) {
                    val lookupKey = session.accountKey.ifBlank {
                        if (isBiswo) PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY else ""
                    }
                    val acct = if (lookupKey.isNotBlank()) {
                        db.collection("admin_accounts").document(lookupKey).get().await()
                            .toObject(AdminAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null

                    if (acct != null && !acct.active && !isBiswo) {
                        return Result.failure(
                            IllegalStateException("Access removed by the Main Super User.")
                        )
                    }

                    if (isBiswo) {
                        reclaimSoleSuperAdminOwnership(uid, settings)
                        val repaired = session.copy(
                            role = AdminRole.SUPER_ADMIN.name,
                            username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
                            displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
                        )
                        if (!session.isSuperAdmin) {
                            db.collection("admins").document(uid).update(
                                mapOf(
                                    "role" to AdminRole.SUPER_ADMIN.name,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                        return Result.success(repaired)
                    }

                    // Enforce single super admin rule: all other accounts are standard ADMIN
                    if (session.isSuperAdmin) {
                        val downgraded = session.copy(role = AdminRole.ADMIN.name)
                        db.collection("admins").document(uid).update(
                            mapOf(
                                "role" to AdminRole.ADMIN.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        return Result.success(downgraded)
                    }
                    return Result.success(session)
                }
            }

            val cleanDisplay = if (isBiswo) {
                PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            } else {
                (user.displayName ?: "").trim()
                    .ifBlank { email.substringBefore('@').ifBlank { "Member" } }
                    .take(80)
            }

            val accountKey = if (isBiswo) {
                PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY
            } else {
                val emailSlug = normalizeAccountKey(email.substringBefore('@').ifBlank { "user" }).take(20)
                val uidSuffix = normalizeAccountKey(uid.take(6))
                "${emailSlug}_${uidSuffix}".take(40)
            }

            val existingAcctSnap = db.collection("admin_accounts").document(accountKey).get().await()
            val existingAcct = if (existingAcctSnap.exists()) {
                existingAcctSnap.toObject(
                    AdminAccount::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }

            if (existingAcct != null && !existingAcct.active && !isBiswo) {
                return Result.failure(
                    IllegalStateException("Your account has been disabled by the Main Super User (Biswo).")
                )
            }

            val resolvedRole = if (isBiswo) {
                AdminRole.SUPER_ADMIN.name
            } else {
                AdminRole.ADMIN.name
            }
            val resolvedUsername = if (isBiswo) {
                PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            } else {
                existingAcct?.username?.ifBlank { accountKey } ?: accountKey
            }
            val resolvedDisplay = if (isBiswo) {
                PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            } else {
                existingAcct?.displayName?.ifBlank { cleanDisplay } ?: cleanDisplay
            }

            val batch = db.batch()
            if (settings == null) {
                val hashedDefaultKey = PasswordHasher.hashSecret(PicnicFinancialMath.MASTER_AUTH_KEY)
                batch.set(
                    settingsRef,
                    mapOf(
                        "workspaceName" to "Picnic Planner",
                        "currencySymbol" to "$",
                        "sharedKeyHash" to hashedDefaultKey.hash,
                        "sharedKeySalt" to hashedDefaultKey.salt,
                        "superAdminUid" to if (isBiswo) uid else "pending_biswo",
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else if (isBiswo && settings.superAdminUid != uid) {
                batch.update(
                    settingsRef,
                    mapOf(
                        "superAdminUid" to uid,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (existingAcct == null) {
                val defaultSecret = if (isBiswo) PicnicFinancialMath.MASTER_SUPER_ADMIN_ALIAS else UUID.randomUUID().toString()
                val hashedPassword = PasswordHasher.hashSecret(defaultSecret)
                batch.set(
                    db.collection("admin_accounts").document(accountKey),
                    mapOf(
                        "accountKey" to accountKey,
                        "username" to resolvedUsername,
                        "displayName" to resolvedDisplay,
                        "email" to email,
                        "role" to resolvedRole,
                        "passwordHash" to hashedPassword.hash,
                        "passwordSalt" to hashedPassword.salt,
                        "active" to true,
                        "linkedUid" to uid,
                        "createdByUsername" to resolvedUsername,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else if (existingAcct.linkedUid.isBlank()) {
                batch.update(
                    db.collection("admin_accounts").document(accountKey),
                    mapOf(
                        "linkedUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("admins").document(uid),
                mapOf(
                    "uid" to uid,
                    "accountKey" to accountKey,
                    "username" to resolvedUsername,
                    "displayName" to resolvedDisplay,
                    "email" to email,
                    "role" to resolvedRole,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to resolvedUsername,
                    "actionType" to "ADMIN_LOGIN",
                    "entityType" to "ADMIN",
                    "entityId" to uid,
                    "summary" to "Signed in $resolvedUsername (${AdminRole.fromRaw(resolvedRole).label})",
                    "details" to "Google account verified and workspace unlocked.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            if (isBiswo) {
                reclaimSoleSuperAdminOwnership(uid, settings)
            }
            Result.success(
                AdminSession(
                    id = uid,
                    uid = uid,
                    accountKey = accountKey,
                    username = resolvedUsername,
                    displayName = resolvedDisplay,
                    email = email,
                    role = resolvedRole
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun bootstrapSuperAdmin(
        workspaceName: String,
        currencySymbol: String,
        username: String,
        displayName: String,
        password: String,
        sharedAuthKey: String
    ): Result<AdminSession> {
        val path = "settings/shared_auth"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Google Sign-In is required.")
            val uid = user.uid
            val email = (user.email ?: "").trim().lowercase()
            val isBiswo = PicnicFinancialMath.isMasterSuperAdminEmail(email) ||
                PicnicFinancialMath.isMasterSuperAdmin(email, username)
            val cleanWorkspace = workspaceName.trim()
            val cleanCurrency = currencySymbol.trim().ifBlank { "$" }
            val cleanUsername = if (isBiswo) PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME else username.trim()
            val accountKey = if (isBiswo) PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY else normalizeAccountKey(cleanUsername)
            val cleanDisplay = if (isBiswo) PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME else displayName.trim().ifBlank { cleanUsername }
            val assignedRole = if (isBiswo) AdminRole.SUPER_ADMIN.name else AdminRole.ADMIN.name

            require(cleanWorkspace.length in 2..80) { "Workspace name must be 2–80 characters." }
            require(accountKey.length in 3..40) { "Username must be 3–40 letters, digits, _ or -." }
            require(password.length >= 6) { "Password must be at least 6 characters." }
            require(sharedAuthKey.length >= 6) { "Shared authentication key must be at least 6 characters." }

            val hashedKey = PasswordHasher.hashSecret(sharedAuthKey)
            val hashedPassword = PasswordHasher.hashSecret(password)

            val batch = db.batch()
            val settingsRef = db.collection("settings").document("shared_auth")
            batch.set(
                settingsRef,
                mapOf(
                    "workspaceName" to cleanWorkspace,
                    "currencySymbol" to cleanCurrency,
                    "sharedKeyHash" to hashedKey.hash,
                    "sharedKeySalt" to hashedKey.salt,
                    "superAdminUid" to if (isBiswo) uid else "pending_biswo",
                    "updatedByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val accountRef = db.collection("admin_accounts").document(accountKey)
            batch.set(
                accountRef,
                mapOf(
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "email" to email,
                    "role" to assignedRole,
                    "passwordHash" to hashedPassword.hash,
                    "passwordSalt" to hashedPassword.salt,
                    "active" to true,
                    "linkedUid" to uid,
                    "createdByUsername" to cleanUsername,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val adminRef = db.collection("admins").document(uid)
            batch.set(
                adminRef,
                mapOf(
                    "uid" to uid,
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "email" to email,
                    "role" to assignedRole,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())
            batch.set(
                logRef,
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to cleanUsername,
                    "actionType" to "WORKSPACE_CREATED",
                    "entityType" to "ADMIN",
                    "entityId" to uid,
                    "summary" to "Workspace '$cleanWorkspace' initialized by $cleanUsername",
                    "details" to "Configured shared authentication key and primary workspace account.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(
                AdminSession(
                    id = uid,
                    uid = uid,
                    accountKey = accountKey,
                    username = cleanUsername,
                    displayName = cleanDisplay,
                    email = email,
                    role = assignedRole
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyAndUnlockAdmin(
        username: String,
        password: String,
        sharedAuthKey: String
    ): Result<AdminSession> {
        var path = "settings/shared_auth"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Google Sign-In is required.")
            val uid = user.uid
            val accountKey = normalizeAccountKey(username)
            require(accountKey.length in 3..40) { "Enter a valid admin username." }
            require(password.isNotEmpty()) { "Enter your admin password." }
            require(sharedAuthKey.isNotEmpty()) { "Enter the shared authentication key." }

            val settingsSnap = db.collection("settings").document("shared_auth").get().await()
            if (!settingsSnap.exists()) {
                return Result.failure(IllegalStateException("Workspace is not initialized yet."))
            }
            val settings = settingsSnap.toObject(
                SharedAuthSettings::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Failed to read workspace settings."))

            if (!PasswordHasher.verifySecret(sharedAuthKey, settings.sharedKeyHash, settings.sharedKeySalt)) {
                return Result.failure(IllegalArgumentException("Invalid shared authentication key."))
            }

            path = "admin_accounts/$accountKey"
            val accountSnap = db.collection("admin_accounts").document(accountKey).get().await()
            if (!accountSnap.exists()) {
                return Result.failure(IllegalArgumentException("Admin username or password is incorrect."))
            }
            val account = accountSnap.toObject(
                AdminAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Invalid admin account record."))

            if (!account.active) {
                return Result.failure(IllegalStateException("This admin account has been deactivated by the Super Admin."))
            }

            if (!PasswordHasher.verifySecret(password, account.passwordHash, account.passwordSalt)) {
                return Result.failure(IllegalArgumentException("Admin username or password is incorrect."))
            }

            val googleEmail = user.email.orEmpty().trim().lowercase()
            if (account.email.isNotBlank() && !account.email.trim().equals(googleEmail, ignoreCase = true)) {
                return Result.failure(
                    IllegalStateException("This admin account is bound to Google account ${account.email}.")
                )
            }
            if (account.linkedUid.isNotBlank() && account.linkedUid != uid) {
                return Result.failure(
                    IllegalStateException("This admin username is already linked to a different Google account.")
                )
            }

            val batch = db.batch()
            if (account.linkedUid.isBlank()) {
                batch.update(
                    db.collection("admin_accounts").document(accountKey),
                    mapOf(
                        "linkedUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val adminDoc = db.collection("admins").document(uid)
            val existingAdmin = adminDoc.get().await()
            if (!existingAdmin.exists()) {
                batch.set(
                    adminDoc,
                    mapOf(
                        "uid" to uid,
                        "accountKey" to account.accountKey,
                        "username" to account.username,
                        "displayName" to account.displayName,
                        "email" to googleEmail,
                        "role" to account.role,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val logRef = db.collection("activity_logs").document(UUID.randomUUID().toString())
            batch.set(
                logRef,
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to account.username,
                    "actionType" to "ADMIN_LOGIN",
                    "entityType" to "ADMIN",
                    "entityId" to uid,
                    "summary" to "Admin ${account.username} unlocked workspace",
                    "details" to "Verified username, password, and shared authentication key.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()

            Result.success(
                AdminSession(
                    id = uid,
                    uid = uid,
                    accountKey = account.accountKey,
                    username = account.username,
                    displayName = account.displayName,
                    email = googleEmail.ifBlank { account.email },
                    role = account.role
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeSharedSettings(): Flow<SharedAuthSettings?> = flow {
        val uid = requireUserId()
        val path = "settings/shared_auth"
        emitAll(
            db.collection("settings").document("shared_auth")
                .snapshots()
                .map { it.toObject(SharedAuthSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreExceptionOrNull>()
                    handleStreamError(error, OperationType.GET, path, uid)
                }
        )
    }

    fun observeAdminAccounts(): Flow<List<AdminAccount>> = flow {
        val uid = requireUserId()
        val path = "admin_accounts"
        emitAll(
            db.collection("admin_accounts")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .map { acct ->
                            if (PicnicFinancialMath.isMasterSuperAdmin(acct.email, acct.username, acct.accountKey)) {
                                acct.copy(
                                    username = "biswo.py",
                                    displayName = if (acct.displayName.isNotBlank() && acct.displayName != "Chief Organizer") acct.displayName else "biswo.py",
                                    role = AdminRole.SUPER_ADMIN.name
                                )
                            } else if (acct.accountKey != "super_dummy" && acct.accountKey != "superadmin") {
                                acct.copy(role = AdminRole.ADMIN.name)
                            } else {
                                acct
                            }
                        }
                        .sortedWith(compareByDescending<AdminAccount> { it.roleEnum == AdminRole.SUPER_ADMIN }.thenBy { it.username.lowercase() })
                }
                .catch { error -> handleStreamError(error, OperationType.LIST, path, uid) }
        )
    }

    private suspend fun requireMainSuperAdmin(currentAdmin: AdminSession) {
        val settingsSnap = db.collection("settings").document("shared_auth").get().await()
        val superUid = settingsSnap.getString("superAdminUid")
        check(PicnicFinancialMath.canManageAdmins(currentAdmin, superUid)) {
            "Only the Main Super User (Biswo) can add or remove users and super admins."
        }
    }

    suspend fun createAdminAccount(
        currentAdmin: AdminSession,
        username: String,
        displayName: String,
        email: String,
        role: AdminRole,
        initialPassword: String
    ): Result<Unit> {
        val cleanUsername = username.trim()
        val accountKey = normalizeAccountKey(cleanUsername)
        val path = "admin_accounts/$accountKey"
        return try {
            val uid = requireUserId()
            requireMainSuperAdmin(currentAdmin)
            require(accountKey.length in 3..40) { "Username must be 3–40 characters (letters, digits, _, -)." }
            require(displayName.trim().length in 1..80) { "Display name is required." }
            require(initialPassword.length >= 6) { "Initial password must be at least 6 characters." }

            val existing = db.collection("admin_accounts").document(accountKey).get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("An admin account with username '$cleanUsername' already exists."))
            }

            val enforcedRole = if (PicnicFinancialMath.isMasterSuperAdmin(email, cleanUsername, accountKey)) {
                AdminRole.SUPER_ADMIN
            } else {
                AdminRole.ADMIN
            }

            val hashed = PasswordHasher.hashSecret(initialPassword)
            val batch = db.batch()
            batch.set(
                db.collection("admin_accounts").document(accountKey),
                mapOf(
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to displayName.trim(),
                    "email" to email.trim().lowercase(),
                    "role" to enforcedRole.name,
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "active" to true,
                    "linkedUid" to "",
                    "createdByUsername" to currentAdmin.username,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.username,
                    "actionType" to "ADMIN_CREATED",
                    "entityType" to "ADMIN",
                    "entityId" to accountKey,
                    "summary" to "Created ${enforcedRole.label} account '$cleanUsername'",
                    "details" to "Display name: ${displayName.trim()}${if (email.isNotBlank()) ", Email: ${email.trim()}" else ""}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setAdminActiveStatus(
        currentAdmin: AdminSession,
        target: AdminAccount,
        active: Boolean
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        val path = "admin_accounts/$docKey"
        return try {
            val uid = requireUserId()
            requireMainSuperAdmin(currentAdmin)
            require(target.linkedUid != uid) { "You cannot deactivate your own active Super Admin account." }
            require(!PicnicFinancialMath.isMasterSuperAdmin(target.email, target.username, target.accountKey)) {
                "The Main Super User (Biswo) cannot be deactivated."
            }

            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(docKey),
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (!active && target.linkedUid.isNotBlank()) {
                val linkedSnap = db.collection("admins").document(target.linkedUid).get().await()
                if (linkedSnap.exists()) {
                    batch.delete(linkedSnap.reference)
                }
            } else if (active && target.linkedUid.isNotBlank()) {
                val linkedRef = db.collection("admins").document(target.linkedUid)
                val linkedSnap = linkedRef.get().await()
                if (!linkedSnap.exists()) {
                    batch.set(
                        linkedRef,
                        mapOf(
                            "uid" to target.linkedUid,
                            "accountKey" to docKey,
                            "username" to target.username,
                            "displayName" to target.displayName,
                            "email" to target.email,
                            "role" to AdminRole.ADMIN.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    batch.update(
                        linkedRef,
                        mapOf(
                            "role" to AdminRole.ADMIN.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.username,
                    "actionType" to if (active) "ADMIN_ACTIVATED" else "ADMIN_DEACTIVATED",
                    "entityType" to "ADMIN",
                    "entityId" to docKey,
                    "summary" to "${if (active) "Activated" else "Deactivated"} admin '${target.username}'",
                    "details" to "Role: ${target.roleEnum.label}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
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

    suspend fun deleteAdminAccount(
        currentAdmin: AdminSession,
        target: AdminAccount
    ): Result<Unit> {
        val docKey = target.accountKey.ifBlank { target.id }
        val path = "admin_accounts/$docKey"
        return try {
            val uid = requireUserId()
            requireMainSuperAdmin(currentAdmin)
            require(target.linkedUid != uid) { "You cannot delete your own active Super Admin account." }
            require(!PicnicFinancialMath.isMasterSuperAdmin(target.email, target.username, target.accountKey)) {
                "The Main Super User (Biswo) cannot be deleted."
            }

            val batch = db.batch()
            val acctSnap = db.collection("admin_accounts").document(docKey).get().await()
            if (acctSnap.exists()) {
                batch.delete(acctSnap.reference)
            }
            val deletedAdminIds = mutableSetOf<String>()
            if (target.linkedUid.isNotBlank() && target.linkedUid != uid) {
                val linkedSnap = db.collection("admins").document(target.linkedUid).get().await()
                if (linkedSnap.exists()) {
                    batch.delete(linkedSnap.reference)
                    deletedAdminIds.add(linkedSnap.id)
                }
            }
            // Also sweep any orphaned admins docs matching this accountKey so deactivated or stale sessions never block removal
            val matchingAdmins = db.collection("admins").whereEqualTo("accountKey", docKey).get().await()
            matchingAdmins.documents.forEach { doc ->
                if (doc.id != uid && deletedAdminIds.add(doc.id)) {
                    batch.delete(doc.reference)
                }
            }
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.username,
                    "actionType" to "ADMIN_DELETED",
                    "entityType" to "ADMIN",
                    "entityId" to docKey,
                    "summary" to "Deleted admin account '${target.username}'",
                    "details" to "Removed admin credentials and session mapping.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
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

    private suspend fun reclaimSoleSuperAdminOwnership(biswoUid: String, currentSettings: SharedAuthSettings?) {
        try {
            if (currentSettings != null && currentSettings.superAdminUid != biswoUid) {
                db.collection("settings").document("shared_auth").update(
                    mapOf(
                        "superAdminUid" to biswoUid,
                        "updatedByUid" to biswoUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val accountsSnap = db.collection("admin_accounts").get().await()
            val adminsSnap = db.collection("admins").get().await()
            val batch = db.batch()
            var hasWrites = false

            accountsSnap.documents.forEach { doc ->
                val acct = doc.toObject(AdminAccount::class.java) ?: return@forEach
                val key = acct.accountKey.ifBlank { doc.id }
                if (PicnicFinancialMath.isMasterSuperAdmin(acct.email, acct.username, key)) {
                    return@forEach
                }
                val slug = (acct.username + key + acct.displayName + acct.email).lowercase().replace(Regex("[^a-z0-9]"), "")
                if (slug.contains("alokkumar") && acct.linkedUid != biswoUid) {
                    batch.delete(doc.reference)
                    hasWrites = true
                } else if (acct.role == AdminRole.SUPER_ADMIN.name) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "role" to AdminRole.ADMIN.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                }
            }

            adminsSnap.documents.forEach { doc ->
                if (doc.id == biswoUid) return@forEach
                val sess = doc.toObject(AdminSession::class.java) ?: return@forEach
                if (PicnicFinancialMath.isMasterSuperAdmin(sess.email, sess.username, sess.accountKey)) {
                    return@forEach
                }
                val slug = (sess.username + sess.accountKey + sess.displayName + sess.email).lowercase().replace(Regex("[^a-z0-9]"), "")
                if (slug.contains("alokkumar")) {
                    batch.delete(doc.reference)
                    hasWrites = true
                } else if (sess.role == AdminRole.SUPER_ADMIN.name) {
                    batch.update(
                        doc.reference,
                        mapOf(
                            "role" to AdminRole.ADMIN.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                }
            }

            if (hasWrites) {
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admin_accounts")
        }
    }

    suspend fun changeOwnPassword(
        currentAdmin: AdminSession,
        currentPassword: String,
        newPassword: String
    ): Result<Unit> {
        val path = "admin_accounts/${currentAdmin.accountKey}"
        return try {
            val uid = requireUserId()
            require(newPassword.length >= 6) { "New password must be at least 6 characters." }
            val snap = db.collection("admin_accounts").document(currentAdmin.accountKey).get().await()
            val account = snap.toObject(AdminAccount::class.java)
                ?: return Result.failure(IllegalStateException("Admin account not found."))

            if (!PasswordHasher.verifySecret(currentPassword, account.passwordHash, account.passwordSalt)) {
                return Result.failure(IllegalArgumentException("Current password is incorrect."))
            }

            val hashed = PasswordHasher.hashSecret(newPassword)
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(currentAdmin.accountKey),
                mapOf(
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.username,
                    "actionType" to "PASSWORD_CHANGED",
                    "entityType" to "ADMIN",
                    "entityId" to currentAdmin.accountKey,
                    "summary" to "Admin '${currentAdmin.username}' changed password",
                    "details" to "Password updated with fresh PBKDF2 salt.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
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

    suspend fun updateSharedSettings(
        currentAdmin: AdminSession,
        workspaceName: String,
        currencySymbol: String,
        newSharedKey: String?
    ): Result<Unit> {
        val path = "settings/shared_auth"
        return try {
            val uid = requireUserId()
            requireMainSuperAdmin(currentAdmin)
            require(workspaceName.trim().length in 2..80) { "Workspace name must be 2–80 characters." }
            val cleanCurrency = currencySymbol.trim().ifBlank { "$" }

            val updates = mutableMapOf<String, Any>(
                "workspaceName" to workspaceName.trim(),
                "currencySymbol" to cleanCurrency,
                "updatedByUid" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!newSharedKey.isNullOrBlank()) {
                require(newSharedKey.length >= 6) { "Shared authentication key must be at least 6 characters." }
                val hashed = PasswordHasher.hashSecret(newSharedKey)
                updates["sharedKeyHash"] = hashed.hash
                updates["sharedKeySalt"] = hashed.salt
            }

            val batch = db.batch()
            batch.update(db.collection("settings").document("shared_auth"), updates)
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to currentAdmin.username,
                    "actionType" to if (!newSharedKey.isNullOrBlank()) "SHARED_KEY_UPDATED" else "SETTINGS_UPDATED",
                    "entityType" to "SETTINGS",
                    "entityId" to "shared_auth",
                    "summary" to if (!newSharedKey.isNullOrBlank()) {
                        "Shared authentication key & workspace updated by ${currentAdmin.username}"
                    } else {
                        "Workspace settings updated by ${currentAdmin.username}"
                    },
                    "details" to "Workspace: ${workspaceName.trim()}, Currency: $cleanCurrency",
                    "createdAt" to FieldValue.serverTimestamp()
                )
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

    suspend fun logSignOut(currentAdmin: AdminSession?) {
        val uid = auth.currentUser?.uid ?: return
        val username = currentAdmin?.username ?: auth.currentUser?.email ?: "admin"
        try {
            db.collection("activity_logs").document(UUID.randomUUID().toString()).set(
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to username,
                    "actionType" to "ADMIN_LOGOUT",
                    "entityType" to "ADMIN",
                    "entityId" to uid,
                    "summary" to "Admin $username signed out",
                    "details" to "Closed authenticated session.",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "activity_logs")
        }
    }

    private fun handleStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}

private typealias FirebaseFirestoreExceptionOrNull = com.google.firebase.firestore.FirebaseFirestoreException
