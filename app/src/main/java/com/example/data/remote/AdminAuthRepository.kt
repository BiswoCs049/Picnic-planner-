package com.example.data.remote

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.R
import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.SharedAuthSettings
import com.example.data.model.TemporaryPasswordResult
import com.example.data.model.WorkspaceAuthStatus
import com.example.data.security.PasswordHasher
import com.example.data.security.TrustedDeviceStore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface GateAccessResult {
    data class Unlocked(val session: AdminSession) : GateAccessResult
    data class MustChangePassword(
        val session: AdminSession,
        val expiresAtMillis: Long? = null
    ) : GateAccessResult
    data class SignInRequired(
        val suggestedUsername: String = "",
        val infoMessage: String? = null,
        val isUntrustedDevice: Boolean = false,
        val canOfferTrustDevice: Boolean = false,
        val trustedDeviceLabel: String = ""
    ) : GateAccessResult
}

sealed interface SessionStatus {
    data class Active(val session: AdminSession) : SessionStatus
    data class Revoked(val reason: String) : SessionStatus
}

class AdminAuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val devicePrefs: SharedPreferences? = null,
    private val trustedDeviceStore: TrustedDeviceStore? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        devicePrefs = context.applicationContext.getSharedPreferences(DEVICE_AUTH_PREFS, Context.MODE_PRIVATE),
        trustedDeviceStore = TrustedDeviceStore(context.applicationContext)
    )

    private val governance by lazy { AdminGovernanceService(db, auth) }
    private val trustedDevices by lazy {
        trustedDeviceStore?.let { TrustedDeviceRepository(db, it, auth) }
    }
    private val refreshedAdminsFlow = MutableStateFlow<List<AdminAccount>?>(null)

    companion object {
        private const val DEVICE_AUTH_PREFS = "picnic_device_auth"
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_DURATION_MILLIS = 5 * 60 * 1000L

        private val memoryFailedAttempts = ConcurrentHashMap<String, Int>()
        private val memoryLockedUntil = ConcurrentHashMap<String, Long>()

        fun currentClientLabel(): String {
            val mfg = Build.MANUFACTURER.orEmpty().trim()
            val model = Build.MODEL.orEmpty().trim()
            val raw = listOf(mfg, model).filter { it.isNotBlank() }.distinct().joinToString(" ")
            return (raw.ifBlank { "Android Device" } + " (Android ${Build.VERSION.RELEASE ?: ""})").trim().take(100)
        }

        fun clearRateLimitForTest(accountKey: String) {
            memoryFailedAttempts.remove(accountKey)
            memoryLockedUntil.remove(accountKey)
        }

        fun clearLocalDeviceUnlock(context: Context, uid: String?) {
            if (uid.isNullOrBlank()) return
            context.applicationContext
                .getSharedPreferences(DEVICE_AUTH_PREFS, Context.MODE_PRIVATE)
                .edit()
                .remove("unlocked_$uid")
                .apply()
        }
    }

    private fun isDeviceUnlocked(uid: String): Boolean =
        devicePrefs?.getBoolean("unlocked_$uid", false) == true

    private fun markDeviceUnlocked(uid: String) {
        devicePrefs?.edit()?.putBoolean("unlocked_$uid", true)?.apply()
    }

    fun clearLocalDeviceUnlock(uid: String? = auth.currentUser?.uid) {
        if (uid.isNullOrBlank()) return
        devicePrefs?.edit()?.remove("unlocked_$uid")?.apply()
    }

    private fun getLockedUntilMillis(accountKey: String): Long {
        val prefVal = devicePrefs?.getLong("locked_until_$accountKey", 0L) ?: 0L
        val memVal = memoryLockedUntil[accountKey] ?: 0L
        return maxOf(prefVal, memVal)
    }

    private fun recordFailedLoginAttempt(accountKey: String): Pair<Int, Long> {
        val now = System.currentTimeMillis()
        val existingLock = getLockedUntilMillis(accountKey)
        if (existingLock > now) {
            return MAX_FAILED_ATTEMPTS to existingLock
        }
        val prevCount = maxOf(
            devicePrefs?.getInt("fail_count_$accountKey", 0) ?: 0,
            memoryFailedAttempts[accountKey] ?: 0
        )
        val nextCount = prevCount + 1
        val lockUntil = if (nextCount >= MAX_FAILED_ATTEMPTS) now + LOCKOUT_DURATION_MILLIS else 0L
        memoryFailedAttempts[accountKey] = nextCount
        if (lockUntil > 0L) memoryLockedUntil[accountKey] = lockUntil else memoryLockedUntil.remove(accountKey)
        devicePrefs?.edit()
            ?.putInt("fail_count_$accountKey", nextCount)
            ?.putLong("locked_until_$accountKey", lockUntil)
            ?.apply()
        return nextCount to lockUntil
    }

    private fun resetFailedLoginAttempts(accountKey: String) {
        memoryFailedAttempts.remove(accountKey)
        memoryLockedUntil.remove(accountKey)
        devicePrefs?.edit()
            ?.remove("fail_count_$accountKey")
            ?.remove("locked_until_$accountKey")
            ?.apply()
    }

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

    private fun DocumentSnapshot.toSafeAdminAccount(): AdminAccount? {
        if (!exists()) return null
        val parsed = runCatching {
            toObject(AdminAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull() ?: data?.let { AdminAccountListBuilder.parseAdminAccountFromMap(id, it) }
        return parsed?.let { acct ->
            val resolvedKey = acct.accountKey.ifBlank { id }
            acct.copy(
                id = id,
                accountKey = resolvedKey,
                username = acct.username.ifBlank { resolvedKey }
            )
        }
    }

    private fun DocumentSnapshot.toSafeAdminSession(): AdminSession? {
        if (!exists()) return null
        val parsed = runCatching {
            toObject(AdminSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }.getOrNull() ?: data?.let { AdminAccountListBuilder.parseAdminSessionFromMap(id, it) }
        return parsed?.copy(
            id = id,
            uid = parsed.uid.ifBlank { id }
        )
    }

    private suspend fun findInvitedAccountByEmail(email: String): AdminAccount? {
        if (email.isBlank()) return null
        return try {
            val snap = db.collection("admin_accounts")
                .whereEqualTo("email", email)
                .limit(5)
                .get()
                .await()
            snap.documents.mapNotNull { it.toSafeAdminAccount() }
                .firstOrNull { !PicnicFinancialMath.isMasterSuperAdmin(it.email, it.username, it.accountKey) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun checkGateAccess(): Result<GateAccessResult> {
        val path = "admins"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Please sign in with Google before continuing.")
            val uid = user.uid
            val email = (user.email ?: "").trim().lowercase()
            val isBiswo = PicnicFinancialMath.isMasterSuperAdminEmail(email)

            if (isBiswo) {
                val settingsSnap = db.collection("settings").document("shared_auth").get().await()
                if (!settingsSnap.exists()) {
                    // Fresh workspace — require first-time setup with password & shared key
                    return Result.success(
                        GateAccessResult.SignInRequired(
                            suggestedUsername = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
                            infoMessage = "Complete first-time setup with your password and Shared Key. This phone will be registered as your trusted device.",
                            canOfferTrustDevice = true
                        )
                    )
                }

                val deviceStatus = trustedDevices?.fetchStatus(email)?.getOrElse {
                    TrustedDeviceStatus.NoneRegistered
                } ?: TrustedDeviceStatus.NoneRegistered

                when (deviceStatus) {
                    is TrustedDeviceStatus.ThisDeviceTrusted -> {
                        val biswoSession = unlockOrProvisionMasterBiswo(uid, email).getOrThrow()
                        markDeviceUnlocked(uid)
                        return Result.success(GateAccessResult.Unlocked(biswoSession))
                    }
                    is TrustedDeviceStatus.OtherDeviceTrusted -> {
                        clearLocalDeviceUnlock(uid)
                        return Result.success(
                            GateAccessResult.SignInRequired(
                                suggestedUsername = "",
                                isUntrustedDevice = true,
                                canOfferTrustDevice = false,
                                trustedDeviceLabel = deviceStatus.record.deviceLabel,
                                infoMessage = "Untrusted device detected. Only your trusted device (${deviceStatus.record.deviceLabel}) can open without a password. Enter your Admin ID, Password, and Shared Key."
                            )
                        )
                    }
                    TrustedDeviceStatus.NoneRegistered -> {
                        clearLocalDeviceUnlock(uid)
                        return Result.success(
                            GateAccessResult.SignInRequired(
                                suggestedUsername = "",
                                isUntrustedDevice = false,
                                canOfferTrustDevice = true,
                                infoMessage = "No trusted device is bound yet. Enter your Admin ID, Password, and Shared Key to sign in and register this phone."
                            )
                        )
                    }
                }
            }

            val existingAdminSnap = db.collection("admins").document(uid).get().await()
            val session = existingAdminSnap.toSafeAdminSession()

            val acct = if (session != null && session.accountKey.isNotBlank()) {
                db.collection("admin_accounts").document(session.accountKey).get().await().toSafeAdminAccount()
            } else {
                findInvitedAccountByEmail(email)
            }

            if (acct != null) {
                if (acct.isSoftDeleted) {
                    clearLocalDeviceUnlock(uid)
                    return Result.failure(IllegalStateException("This admin account has been removed by biswo.py."))
                }
                when (acct.statusEnum) {
                    AdminAccountStatus.PENDING -> {
                        clearLocalDeviceUnlock(uid)
                        return Result.success(
                            GateAccessResult.SignInRequired(
                                suggestedUsername = acct.username,
                                infoMessage = "Your access request '@${acct.username}' is pending approval from Master Super Admin biswo.py."
                            )
                        )
                    }
                    AdminAccountStatus.REJECTED -> {
                        clearLocalDeviceUnlock(uid)
                        return Result.failure(IllegalStateException("Your admin access request was rejected by biswo.py."))
                    }
                    AdminAccountStatus.SUSPENDED -> {
                        clearLocalDeviceUnlock(uid)
                        return Result.failure(IllegalStateException("Your admin account has been suspended by biswo.py."))
                    }
                    AdminAccountStatus.INACTIVE -> {
                        clearLocalDeviceUnlock(uid)
                        return Result.failure(IllegalStateException("Your admin account has been disabled by the Super Admin (biswo.py)."))
                    }
                    AdminAccountStatus.ACTIVE -> if (!acct.active) {
                        clearLocalDeviceUnlock(uid)
                        return Result.failure(IllegalStateException("Your admin account has been disabled by the Super Admin (biswo.py)."))
                    }
                }
            }

            // Only the single owner-registered trusted device may skip password login.
            // Any other account or device must always enter Admin ID, Password, and Shared Key.
            clearLocalDeviceUnlock(uid)
            val promptInfo = "Admin ID, Password, and Shared Authentication Key are required on this device."
            Result.success(
                GateAccessResult.SignInRequired(
                    suggestedUsername = "",
                    infoMessage = promptInfo,
                    isUntrustedDevice = true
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
        return checkGateAccess().fold(
            onSuccess = { gate ->
                when (gate) {
                    is GateAccessResult.Unlocked -> Result.success(gate.session)
                    is GateAccessResult.MustChangePassword -> Result.failure(
                        IllegalStateException("You must change your temporary password before continuing.")
                    )
                    is GateAccessResult.SignInRequired -> Result.failure(
                        IllegalStateException(
                            gate.infoMessage ?: "Sign in with your admin username, password, and shared key."
                        )
                    )
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    private suspend fun unlockOrProvisionMasterBiswo(
        uid: String,
        email: String
    ): Result<AdminSession> {
        val path = "admins"
        return try {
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
            val existingSession = existingAdminSnap.toSafeAdminSession()
            val existingBiswoSnap = AdminGovernanceService.resolveMasterBiswoDocument(
                db,
                existingSession?.accountKey.orEmpty()
            )
            val resolvedAccountKey = existingBiswoSnap?.id
                ?.ifBlank { PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY }
                ?: existingSession?.accountKey?.ifBlank { PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY }
                ?: PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY
            val existingAcct = existingBiswoSnap?.toSafeAdminAccount()

            if (existingSession != null && existingAcct != null) {
                reclaimSoleSuperAdminOwnership(uid, settings)
                val resolvedEmail = email.ifBlank { existingSession.email }.trim().lowercase()
                val repaired = existingSession.copy(
                    accountKey = resolvedAccountKey,
                    role = AdminRole.SUPER_ADMIN.name,
                    username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
                    displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
                    email = resolvedEmail,
                    permissions = AdminPermission.ALL_KEYS,
                    sessionVersion = existingAcct.sessionVersion.coerceAtLeast(1L),
                    mustChangePassword = false
                )
                existingBiswoSnap.reference.update(
                    mapOf(
                        "linkedUid" to uid,
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "lastLoginClient" to currentClientLabel(),
                        "status" to AdminAccountStatus.ACTIVE.name,
                        "active" to true,
                        "role" to AdminRole.SUPER_ADMIN.name,
                        "permissions" to AdminPermission.ALL_KEYS,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                if (!existingSession.isSuperAdmin ||
                    existingSession.permissions == null ||
                    existingSession.accountKey != resolvedAccountKey
                ) {
                    db.collection("admins").document(uid).update(
                        mapOf(
                            "role" to AdminRole.SUPER_ADMIN.name,
                            "permissions" to AdminPermission.ALL_KEYS,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                return Result.success(repaired)
            }

            val resolvedUsername = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            val resolvedDisplay = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
            val resolvedRole = AdminRole.SUPER_ADMIN.name
            val normalizedEmail = email.trim().lowercase()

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
                        "superAdminUid" to uid,
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else if (settings.superAdminUid != uid) {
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
                val hashedPassword = PasswordHasher.hashSecret(PicnicFinancialMath.MASTER_SUPER_ADMIN_ALIAS)
                batch.set(
                    db.collection("admin_accounts").document(resolvedAccountKey),
                    mapOf(
                        "accountKey" to resolvedAccountKey,
                        "username" to resolvedUsername,
                        "displayName" to resolvedDisplay,
                        "phone" to "",
                        "email" to normalizedEmail,
                        "role" to resolvedRole,
                        "passwordHash" to hashedPassword.hash,
                        "passwordSalt" to hashedPassword.salt,
                        "active" to true,
                        "status" to AdminAccountStatus.ACTIVE.name,
                        "permissions" to AdminPermission.ALL_KEYS,
                        "mustChangePassword" to false,
                        "failedAttempts" to 0,
                        "sessionVersion" to 1L,
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "lastLoginClient" to currentClientLabel(),
                        "linkedUid" to uid,
                        "createdByUsername" to resolvedUsername,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    existingBiswoSnap.reference,
                    mapOf(
                        "linkedUid" to uid,
                        "active" to true,
                        "status" to AdminAccountStatus.ACTIVE.name,
                        "role" to AdminRole.SUPER_ADMIN.name,
                        "permissions" to AdminPermission.ALL_KEYS,
                        "lastLoginAt" to FieldValue.serverTimestamp(),
                        "lastLoginClient" to currentClientLabel(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("admins").document(uid),
                mapOf(
                    "uid" to uid,
                    "accountKey" to resolvedAccountKey,
                    "username" to resolvedUsername,
                    "displayName" to resolvedDisplay,
                    "email" to normalizedEmail,
                    "role" to resolvedRole,
                    "permissions" to AdminPermission.ALL_KEYS,
                    "sessionVersion" to (existingAcct?.sessionVersion ?: 1L),
                    "mustChangePassword" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = resolvedUsername,
                    targetAccountKey = resolvedAccountKey,
                    actionType = "ADMIN_LOGIN",
                    entityId = uid,
                    summary = "Signed in $resolvedUsername (${AdminRole.SUPER_ADMIN.label})",
                    details = "Google account verified and sole Super Admin workspace unlocked."
                )
            )

            batch.commit().await()
            reclaimSoleSuperAdminOwnership(uid, settings)
            Result.success(
                AdminSession(
                    id = uid,
                    uid = uid,
                    accountKey = resolvedAccountKey,
                    username = resolvedUsername,
                    displayName = resolvedDisplay,
                    email = normalizedEmail,
                    role = resolvedRole,
                    permissions = AdminPermission.ALL_KEYS,
                    sessionVersion = existingAcct?.sessionVersion ?: 1L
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
            val permissions = if (isBiswo) AdminPermission.ALL_KEYS else AdminPermission.DEFAULT_STANDARD_KEYS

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

            batch.set(
                db.collection("admin_accounts").document(accountKey),
                mapOf(
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "phone" to "",
                    "email" to email,
                    "role" to assignedRole,
                    "passwordHash" to hashedPassword.hash,
                    "passwordSalt" to hashedPassword.salt,
                    "active" to true,
                    "status" to AdminAccountStatus.ACTIVE.name,
                    "permissions" to permissions,
                    "mustChangePassword" to false,
                    "failedAttempts" to 0,
                    "sessionVersion" to 1L,
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                    "lastLoginClient" to currentClientLabel(),
                    "linkedUid" to uid,
                    "createdByUsername" to cleanUsername,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("admins").document(uid),
                mapOf(
                    "uid" to uid,
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "email" to email,
                    "role" to assignedRole,
                    "permissions" to permissions,
                    "sessionVersion" to 1L,
                    "mustChangePassword" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = cleanUsername,
                    targetAccountKey = accountKey,
                    actionType = "WORKSPACE_CREATED",
                    entityId = uid,
                    summary = "Workspace '$cleanWorkspace' initialized by $cleanUsername",
                    details = "Configured shared authentication key and primary workspace account."
                )
            )

            batch.commit().await()
            if (isBiswo) {
                trustedDevices?.bindCurrentDevice(uid, cleanUsername, email)
                markDeviceUnlocked(uid)
            } else {
                clearLocalDeviceUnlock(uid)
            }
            Result.success(
                AdminSession(
                    id = uid,
                    uid = uid,
                    accountKey = accountKey,
                    username = cleanUsername,
                    displayName = cleanDisplay,
                    email = email,
                    role = assignedRole,
                    permissions = permissions
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun requestAdminAccess(
        username: String,
        fullName: String,
        phone: String,
        password: String,
        sharedAuthKey: String
    ): Result<String> {
        val cleanUsername = username.trim()
        val accountKey = normalizeAccountKey(cleanUsername)
        val cleanName = fullName.trim()
        val cleanPhone = phone.trim()
        val path = "admin_accounts/$accountKey"
        return try {
            val user = auth.currentUser
                ?: throw IllegalStateException("Google Sign-In is required.")
            val cleanEmail = (user.email ?: "").trim().lowercase()
            require(cleanEmail.isNotBlank()) { "Verified Google email is required to request admin access." }
            require(accountKey.length in 3..40 && cleanUsername.any { it.isLetterOrDigit() }) {
                "Username must be 3–40 characters (letters, digits, _, -)."
            }
            require(cleanName.length in 2..80) { "Full name is required (2–80 characters)." }
            val passErr = PasswordHasher.validateStrongPassword(password)
            require(passErr == null) { passErr ?: "Use a stronger password." }
            require(sharedAuthKey.isNotEmpty()) { "Enter the workspace shared authentication key." }
            require(!PicnicFinancialMath.isMasterSuperAdmin(cleanEmail, cleanUsername, accountKey)) {
                "Reserved Super Admin username/email cannot be requested."
            }
            require(!accountKey.contains("alokkumar")) { "That username is reserved." }

            val settingsSnap = db.collection("settings").document("shared_auth").get().await()
            if (!settingsSnap.exists()) {
                return Result.failure(IllegalStateException("Workspace is not initialized yet."))
            }
            val settings = settingsSnap.toObject(SharedAuthSettings::class.java)
                ?: return Result.failure(IllegalStateException("Unable to read workspace settings."))
            if (!PasswordHasher.verifySecret(sharedAuthKey, settings.sharedKeyHash, settings.sharedKeySalt)) {
                return Result.failure(IllegalArgumentException("Invalid shared authentication key."))
            }

            val existing = db.collection("admin_accounts").document(accountKey).get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("Username '$cleanUsername' is already registered."))
            }
            val dupEmail = db.collection("admin_accounts")
                .whereEqualTo("email", cleanEmail)
                .limit(1)
                .get()
                .await()
            if (!dupEmail.isEmpty) {
                return Result.failure(IllegalStateException("Google account '$cleanEmail' already has an admin record."))
            }

            val hashed = PasswordHasher.hashSecret(password)
            db.collection("admin_accounts").document(accountKey).set(
                mapOf(
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to cleanName,
                    "phone" to cleanPhone,
                    "email" to cleanEmail,
                    "role" to AdminRole.ADMIN.name,
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "active" to false,
                    "status" to AdminAccountStatus.PENDING.name,
                    "permissions" to AdminPermission.DEFAULT_STANDARD_KEYS,
                    "mustChangePassword" to false,
                    "failedAttempts" to 0,
                    "sessionVersion" to 1L,
                    "linkedUid" to "",
                    "createdByUsername" to cleanUsername,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                "Access request submitted for '@$cleanUsername'. Wait for Master Super Admin biswo.py to approve your account."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyAndUnlockAdmin(
        username: String,
        password: String,
        sharedAuthKey: String,
        trustThisDevice: Boolean = false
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

            val now = System.currentTimeMillis()
            val localLockedUntil = getLockedUntilMillis(accountKey)
            if (localLockedUntil > now) {
                val minsLeft = ((localLockedUntil - now) / 60_000L) + 1L
                return Result.failure(
                    IllegalStateException("Too many failed attempts. Account locked for ~$minsLeft min.")
                )
            }

            val settingsSnap = db.collection("settings").document("shared_auth").get().await()
            if (!settingsSnap.exists()) {
                return Result.failure(IllegalStateException("Workspace is not initialized yet."))
            }
            val settings = settingsSnap.toObject(
                SharedAuthSettings::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Failed to read workspace settings."))

            val sharedValid = withContext(Dispatchers.Default) {
                PasswordHasher.verifySecret(sharedAuthKey, settings.sharedKeyHash, settings.sharedKeySalt)
            }
            if (!sharedValid) {
                recordFailedLoginAttempt(accountKey)
                return Result.failure(IllegalArgumentException("Invalid shared authentication key."))
            }

            path = "admin_accounts/$accountKey"
            val googleEmailRaw = user.email.orEmpty().trim().lowercase()
            val directSnap = db.collection("admin_accounts").document(accountKey).get().await()
            val accountSnap = when {
                directSnap.exists() -> directSnap
                PicnicFinancialMath.isMasterSuperAdmin("", username, accountKey) ->
                    AdminGovernanceService.resolveMasterBiswoDocument(db, accountKey) ?: directSnap
                googleEmailRaw.isNotBlank() -> {
                    val emailMatches = runCatching {
                        db.collection("admin_accounts")
                            .whereEqualTo("email", googleEmailRaw)
                            .limit(5)
                            .get()
                            .await()
                    }.getOrNull()
                    emailMatches?.documents?.firstOrNull { doc ->
                        val docUser = doc.getString("username").orEmpty().trim()
                        doc.id == accountKey || docUser.equals(username.trim(), ignoreCase = true)
                    } ?: directSnap
                }
                else -> directSnap
            }
            val resolvedAccountKey = accountSnap.id.ifBlank { accountKey }
            if (!accountSnap.exists()) {
                recordFailedLoginAttempt(resolvedAccountKey)
                return Result.failure(IllegalArgumentException("Admin username or password is incorrect."))
            }
            val account = accountSnap.toSafeAdminAccount()
                ?: return Result.failure(IllegalStateException("Invalid admin account record."))

            if (account.isSoftDeleted) {
                return Result.failure(IllegalStateException("This admin account has been removed by the Super Admin."))
            }
            when (account.statusEnum) {
                AdminAccountStatus.PENDING -> return Result.failure(
                    IllegalStateException("This account request is pending approval by biswo.py.")
                )
                AdminAccountStatus.REJECTED -> return Result.failure(
                    IllegalStateException("This admin request was rejected by biswo.py.")
                )
                AdminAccountStatus.SUSPENDED -> return Result.failure(
                    IllegalStateException("This admin account has been suspended by biswo.py.")
                )
                AdminAccountStatus.INACTIVE -> return Result.failure(
                    IllegalStateException("This admin account has been deactivated by the Super Admin.")
                )
                AdminAccountStatus.ACTIVE -> if (!account.active) {
                    return Result.failure(IllegalStateException("This admin account has been deactivated by the Super Admin."))
                }
            }
            if (account.isLockedNow) {
                return Result.failure(
                    IllegalStateException("This admin account is temporarily locked. Contact biswo.py to unlock it.")
                )
            }

            if (!PasswordHasher.verifySecret(password, account.passwordHash, account.passwordSalt)) {
                val (attempts, lockUntil) = recordFailedLoginAttempt(resolvedAccountKey)
                val suffix = if (lockUntil > now) {
                    " Too many attempts — locked for 5 minutes."
                } else {
                    " (${MAX_FAILED_ATTEMPTS - attempts} attempt(s) left before lockout)."
                }
                return Result.failure(IllegalArgumentException("Admin username or password is incorrect.$suffix"))
            }

            if (account.isTempPasswordExpired) {
                return Result.failure(
                    IllegalStateException("Your temporary password has expired (24h limit). Ask biswo.py for a new temporary password.")
                )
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

            resetFailedLoginAttempts(accountKey)
            resetFailedLoginAttempts(resolvedAccountKey)

            val enforcedRole = if (PicnicFinancialMath.isMasterSuperAdmin(account.email, account.username, resolvedAccountKey)) {
                AdminRole.SUPER_ADMIN.name
            } else {
                AdminRole.ADMIN.name
            }
            val effectivePermissions = AdminPermission.normalizeList(
                account.permissions,
                enforcedRole == AdminRole.SUPER_ADMIN.name
            )
            val clientLabel = currentClientLabel()

            val batch = db.batch()
            val acctUpdates = mutableMapOf<String, Any>(
                "lastLoginAt" to FieldValue.serverTimestamp(),
                "lastLoginClient" to clientLabel,
                "failedAttempts" to 0,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (account.linkedUid.isBlank()) {
                acctUpdates["linkedUid"] = uid
            }
            // Transparently upgrade legacy PBKDF2 hash to Argon2id on successful login
            if (PasswordHasher.needsRehash(account.passwordHash)) {
                val upgraded = PasswordHasher.hashSecret(password)
                acctUpdates["passwordHash"] = upgraded.hash
                acctUpdates["passwordSalt"] = upgraded.salt
            }
            batch.update(db.collection("admin_accounts").document(resolvedAccountKey), acctUpdates)

            val adminDoc = db.collection("admins").document(uid)
            val existingAdmin = adminDoc.get().await()
            val existingSess = existingAdmin.toSafeAdminSession()
            if (!existingAdmin.exists() || existingSess == null) {
                batch.set(
                    adminDoc,
                    mapOf(
                        "uid" to uid,
                        "accountKey" to resolvedAccountKey,
                        "username" to account.username,
                        "displayName" to account.displayName,
                        "email" to googleEmail,
                        "role" to enforcedRole,
                        "permissions" to effectivePermissions,
                        "sessionVersion" to account.sessionVersion,
                        "mustChangePassword" to account.mustChangePassword,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                val isAlreadySynced = existingSess.role == enforcedRole &&
                    existingSess.email == googleEmail &&
                    existingSess.permissions == effectivePermissions &&
                    existingSess.sessionVersion == account.sessionVersion
                val sessionUpdates = if (isAlreadySynced) {
                    mapOf(
                        "displayName" to account.displayName,
                        "mustChangePassword" to account.mustChangePassword,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                } else {
                    mapOf(
                        "displayName" to account.displayName,
                        "email" to googleEmail,
                        "role" to enforcedRole,
                        "permissions" to effectivePermissions,
                        "sessionVersion" to account.sessionVersion,
                        "mustChangePassword" to account.mustChangePassword,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                batch.update(adminDoc, sessionUpdates)
            }

            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = account.username,
                    targetAccountKey = resolvedAccountKey,
                    actionType = "ADMIN_LOGIN",
                    entityId = uid,
                    summary = "Admin ${account.username} unlocked workspace",
                    details = "Verified username, Argon2id/PBKDF2 password, and shared authentication key on $clientLabel."
                )
            )
            batch.commit().await()
            if (trustThisDevice && enforcedRole == AdminRole.SUPER_ADMIN.name &&
                PicnicFinancialMath.isMasterSuperAdminEmail(googleEmail)
            ) {
                trustedDevices?.bindCurrentDevice(uid, account.username, googleEmail)
                markDeviceUnlocked(uid)
            } else {
                clearLocalDeviceUnlock(uid)
            }

            Result.success(
                AdminSession(
                    id = uid,
                    uid = uid,
                    accountKey = resolvedAccountKey,
                    username = account.username,
                    displayName = account.displayName,
                    email = googleEmail.ifBlank { account.email.trim().lowercase() },
                    role = enforcedRole,
                    permissions = effectivePermissions,
                    sessionVersion = account.sessionVersion,
                    mustChangePassword = account.mustChangePassword
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun completeForcedPasswordChange(
        currentAdmin: AdminSession,
        currentTempPassword: String,
        newPassword: String
    ): Result<AdminSession> {
        val path = "admin_accounts/${currentAdmin.accountKey}"
        return try {
            val uid = requireUserId()
            val strengthError = PasswordHasher.validateStrongPassword(newPassword)
            require(strengthError == null) { strengthError ?: "Password does not meet complexity rules." }
            require(newPassword != currentTempPassword) { "New password must differ from temporary password." }

            val snap = db.collection("admin_accounts").document(currentAdmin.accountKey).get().await()
            val account = snap.toSafeAdminAccount()
                ?: return Result.failure(IllegalStateException("Admin account not found."))

            if (account.isTempPasswordExpired) {
                return Result.failure(IllegalStateException("Your temporary password has expired. Ask biswo.py to generate a new one."))
            }
            if (!PasswordHasher.verifySecret(currentTempPassword, account.passwordHash, account.passwordSalt)) {
                return Result.failure(IllegalArgumentException("Temporary password is incorrect."))
            }

            val hashed = PasswordHasher.hashSecret(newPassword)
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(currentAdmin.accountKey),
                mapOf(
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "mustChangePassword" to false,
                    "tempPasswordExpiresAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("admins").document(uid),
                mapOf(
                    "mustChangePassword" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = currentAdmin.effectiveUsername,
                    targetAccountKey = currentAdmin.accountKey,
                    actionType = "TEMP_PASSWORD_CHANGED",
                    entityId = currentAdmin.accountKey,
                    summary = "Admin '${currentAdmin.effectiveUsername}' replaced temporary password",
                    details = "Forced password rotation completed using Argon2id."
                )
            )
            batch.commit().await()
            Result.success(currentAdmin.copy(mustChangePassword = false))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeSessionStatus(uid: String, expectedVersion: Long): Flow<SessionStatus> = flow {
        emitAll(
            db.collection("admins").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) {
                        SessionStatus.Revoked("Your admin session was revoked or invalidated by biswo.py.")
                    } else {
                        val session = snap.toSafeAdminSession()
                        if (session == null) {
                            SessionStatus.Revoked("Your admin session is no longer valid.")
                        } else if (session.sessionVersion != expectedVersion && !session.isMainSuperAdmin) {
                            SessionStatus.Revoked("Your credentials or status changed. Please sign in again.")
                        } else {
                            SessionStatus.Active(session)
                        }
                    }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    emit(SessionStatus.Revoked("Session verification expired. Please sign in again."))
                }
        )
    }

    fun observeSharedSettings(): Flow<SharedAuthSettings?> = flow {
        val uid = requireUserId()
        val path = "settings/shared_auth"
        emitAll(
            db.collection("settings").document("shared_auth")
                .snapshots()
                .map { it.toObject(SharedAuthSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleStreamError(error, OperationType.GET, path, uid) }
        )
    }

    fun observeAdminAccounts(): Flow<List<AdminAccount>> = flow {
        requireUserId()
        val path = "admin_accounts"
        val accountsFlow = db.collection("admin_accounts")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc -> doc.toSafeAdminAccount() }
            }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                handleFirestoreError(
                    fsErr ?: (error as? Exception) ?: Exception(error),
                    OperationType.LIST,
                    path
                )
                emit(emptyList())
            }

        val sessionsFlow = db.collection("admins")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc -> doc.toSafeAdminSession() }
            }
            .catch { emit(emptyList()) }

        emitAll(
            combine(accountsFlow, sessionsFlow, refreshedAdminsFlow) { accounts, sessions, refreshed ->
                val liveMerged = AdminAccountListBuilder.mergeAccountsAndSessions(accounts, sessions)
                if (liveMerged.isNotEmpty() || refreshed.isNullOrEmpty()) liveMerged else refreshed
            }
        )
    }

    suspend fun refreshAdminAccounts(): Result<List<AdminAccount>> {
        val path = "admin_accounts"
        return try {
            requireUserId()
            val accountsSnap = runCatching { db.collection("admin_accounts").get(Source.SERVER).await() }
                .getOrElse { db.collection("admin_accounts").get().await() }
            val sessionsSnap = runCatching { db.collection("admins").get(Source.SERVER).await() }
                .getOrElse { db.collection("admins").get().await() }
            val accounts = accountsSnap.documents.mapNotNull { doc -> doc.toSafeAdminAccount() }
            val sessions = sessionsSnap.documents.mapNotNull { doc -> doc.toSafeAdminSession() }
            val merged = AdminAccountListBuilder.mergeAccountsAndSessions(accounts, sessions)
            refreshedAdminsFlow.value = merged
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    private suspend fun requireMainSuperAdmin(currentAdmin: AdminSession) {
        val settingsSnap = db.collection("settings").document("shared_auth").get().await()
        val superUid = settingsSnap.getString("superAdminUid")
        check(PicnicFinancialMath.canManageAdmins(currentAdmin, superUid)) {
            "403 Forbidden: Only the Main Super User (biswo.py) can manage admin accounts."
        }
    }

    suspend fun createAdminAccount(
        currentAdmin: AdminSession,
        username: String,
        displayName: String,
        email: String,
        role: AdminRole,
        initialPassword: String,
        phone: String = "",
        permissions: List<String> = AdminPermission.DEFAULT_STANDARD_KEYS
    ): Result<Unit> {
        val cleanUsername = username.trim()
        val accountKey = normalizeAccountKey(cleanUsername)
        val cleanEmail = email.trim().lowercase()
        val cleanDisplay = displayName.trim()
        val cleanPhone = phone.trim()
        val path = "admin_accounts/$accountKey"
        return try {
            val uid = requireUserId()
            requireMainSuperAdmin(currentAdmin)
            require(accountKey.length in 3..40 && cleanUsername.any { it.isLetterOrDigit() }) {
                "Username must be 3–40 characters (letters, digits, _, -)."
            }
            require(cleanDisplay.length in 1..80) { "Display name is required." }
            require(initialPassword.length >= 6) { "Initial password must be at least 6 characters." }
            require(cleanEmail.isBlank() || (cleanEmail.contains("@") && cleanEmail.substringAfter("@").contains("."))) {
                "Enter a valid Google email address or leave blank."
            }
            require(!PicnicFinancialMath.isMasterSuperAdmin(cleanEmail, cleanUsername, accountKey)) {
                "Only 1 Super Admin (biswo.py) exists in the system."
            }
            require(!accountKey.contains("alokkumar")) {
                "That legacy username is reserved and cannot be used."
            }

            val allAccountsSnap = db.collection("admin_accounts").get().await()
            val allAccounts = allAccountsSnap.documents.mapNotNull { it.toSafeAdminAccount() }
            val usernameDup = allAccounts.firstOrNull { acct ->
                val existingKey = acct.accountKey.ifBlank { acct.id }
                existingKey == accountKey ||
                    acct.username.trim().equals(cleanUsername, ignoreCase = true) ||
                    normalizeAccountKey(acct.username) == accountKey
            }
            if (usernameDup != null) {
                val msg = if (usernameDup.isSoftDeleted) {
                    "Username '$cleanUsername' exists in the deleted archive. Choose another username or purge the deleted record first."
                } else {
                    "An admin account with username '$cleanUsername' already exists."
                }
                return Result.failure(IllegalStateException(msg))
            }

            if (cleanEmail.isNotBlank()) {
                val emailDup = allAccounts.firstOrNull { acct ->
                    acct.email.trim().equals(cleanEmail, ignoreCase = true)
                }
                if (emailDup != null) {
                    return Result.failure(
                        IllegalStateException("Google email '$cleanEmail' is already bound to admin '@${emailDup.username}'.")
                    )
                }
            }

            val enforcedRole = AdminRole.ADMIN
            val normalizedPerms = AdminPermission.normalizeList(permissions, isSuperAdmin = false)
            val creatorUsername = currentAdmin.effectiveUsername
                .ifBlank { PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME }
                .take(40)
            val hashed = withContext(Dispatchers.Default) { PasswordHasher.hashSecret(initialPassword) }
            val batch = db.batch()
            batch.set(
                db.collection("admin_accounts").document(accountKey),
                mapOf(
                    "accountKey" to accountKey,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "phone" to cleanPhone,
                    "email" to cleanEmail,
                    "role" to enforcedRole.name,
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "active" to true,
                    "status" to AdminAccountStatus.ACTIVE.name,
                    "permissions" to normalizedPerms,
                    "mustChangePassword" to false,
                    "failedAttempts" to 0,
                    "sessionVersion" to 1L,
                    "linkedUid" to "",
                    "createdByUsername" to creatorUsername,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = creatorUsername,
                    targetAccountKey = accountKey,
                    actionType = "ADMIN_CREATED",
                    entityId = accountKey,
                    summary = "Created ${enforcedRole.label} account '$cleanUsername'",
                    details = "Managed under biswo.py • Display name: $cleanDisplay${if (cleanEmail.isNotBlank()) ", Email: $cleanEmail" else ""}",
                    newValues = "status=ACTIVE,permissions=${normalizedPerms.joinToString(",")}"
                )
            )
            batch.commit().await()
            runCatching { refreshAdminAccounts() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAdminConfiguration(
        currentAdmin: AdminSession,
        target: AdminAccount,
        displayName: String,
        email: String,
        newPassword: String?,
        phone: String = target.phone,
        newUsername: String = target.username
    ): Result<Unit> {
        val oldKey = target.accountKey.ifBlank { target.id }
        var path = "admin_accounts/$oldKey"
        return try {
            val uid = requireUserId()
            requireMainSuperAdmin(currentAdmin)
            require(!PicnicFinancialMath.isMasterSuperAdmin(target.email, target.username, oldKey)) {
                "The Main Super User (biswo.py) cannot be reconfigured here."
            }
            val cleanUsername = newUsername.trim().ifBlank { target.username.trim() }
            val newKey = normalizeAccountKey(cleanUsername)
            val cleanDisplay = displayName.trim()
            val cleanEmail = email.trim().lowercase()
            val cleanPhone = phone.trim()
            path = "admin_accounts/$newKey"

            require(newKey.length in 3..40 && cleanUsername.any { it.isLetterOrDigit() }) {
                "Username must be 3–40 characters (letters, digits, _, -)."
            }
            require(cleanDisplay.length in 1..80) { "Display name must be 1–80 characters." }
            require(cleanEmail.isBlank() || (cleanEmail.contains("@") && cleanEmail.substringAfter("@").contains("."))) {
                "Enter a valid Google email address or leave blank."
            }
            require(!PicnicFinancialMath.isMasterSuperAdmin(cleanEmail, cleanUsername, newKey)) {
                "Cannot assign the Sole Super Admin username or email to another admin."
            }
            require(!newKey.contains("alokkumar")) {
                "That legacy username is reserved and cannot be used."
            }
            if (!newPassword.isNullOrBlank()) {
                require(newPassword.length >= 6) { "New password must be at least 6 characters." }
            }

            val allAccountsSnap = db.collection("admin_accounts").get().await()
            val otherAccounts = allAccountsSnap.documents
                .filter { it.id != oldKey }
                .mapNotNull { it.toSafeAdminAccount() }

            val usernameConflict = otherAccounts.firstOrNull { acct ->
                val otherKey = acct.accountKey.ifBlank { acct.id }
                otherKey == newKey ||
                    acct.username.trim().equals(cleanUsername, ignoreCase = true) ||
                    normalizeAccountKey(acct.username) == newKey
            }
            if (usernameConflict != null) {
                return Result.failure(
                    IllegalStateException("Username '$cleanUsername' is already used by another admin.")
                )
            }

            if (cleanEmail.isNotBlank()) {
                val emailConflict = otherAccounts.firstOrNull { acct ->
                    acct.email.trim().equals(cleanEmail, ignoreCase = true)
                }
                if (emailConflict != null) {
                    return Result.failure(
                        IllegalStateException("Google email '$cleanEmail' is already used by admin '@${emailConflict.username}'.")
                    )
                }
            }

            val hashedNewPassword = if (!newPassword.isNullOrBlank()) {
                withContext(Dispatchers.Default) { PasswordHasher.hashSecret(newPassword) }
            } else null

            val oldRef = db.collection("admin_accounts").document(oldKey)
            val oldSnap = oldRef.get().await()
            val batch = db.batch()
            val passwordChanged = hashedNewPassword != null
            val nextVersion = if (passwordChanged) target.sessionVersion + 1L else target.sessionVersion

            if (newKey == oldKey && oldSnap.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "email" to cleanEmail,
                    "phone" to cleanPhone,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (hashedNewPassword != null) {
                    updates["passwordHash"] = hashedNewPassword.hash
                    updates["passwordSalt"] = hashedNewPassword.salt
                    updates["mustChangePassword"] = false
                    updates["tempPasswordExpiresAt"] = FieldValue.delete()
                    updates["failedAttempts"] = 0
                    updates["lockedUntil"] = FieldValue.delete()
                    updates["sessionVersion"] = nextVersion
                }
                batch.update(oldRef, updates)
            } else {
                val sourceData = oldSnap.data.orEmpty().toMutableMap()
                val preservedHash = hashedNewPassword?.hash ?: (sourceData["passwordHash"] as? String).orEmpty().ifBlank { target.passwordHash }
                val preservedSalt = hashedNewPassword?.salt ?: (sourceData["passwordSalt"] as? String).orEmpty().ifBlank { target.passwordSalt }
                require(preservedHash.length >= 16 && preservedSalt.length >= 8) {
                    "Cannot rename an orphaned session without a credential record. Reset or recreate password instead."
                }
                val newDocData = mutableMapOf<String, Any>(
                    "accountKey" to newKey,
                    "username" to cleanUsername,
                    "displayName" to cleanDisplay,
                    "phone" to cleanPhone,
                    "email" to cleanEmail,
                    "role" to AdminRole.ADMIN.name,
                    "passwordHash" to preservedHash,
                    "passwordSalt" to preservedSalt,
                    "active" to target.active,
                    "status" to target.statusEnum.name,
                    "permissions" to target.effectivePermissions,
                    "mustChangePassword" to if (passwordChanged) false else target.mustChangePassword,
                    "failedAttempts" to if (passwordChanged) 0 else target.failedAttempts,
                    "sessionVersion" to nextVersion,
                    "linkedUid" to target.linkedUid,
                    "createdByUsername" to target.createdByUsername.ifBlank {
                        currentAdmin.effectiveUsername.ifBlank { PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME }
                    }.take(40),
                    "createdAt" to (oldSnap.getTimestamp("createdAt") ?: target.createdAt ?: FieldValue.serverTimestamp()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!passwordChanged) {
                    oldSnap.getTimestamp("tempPasswordExpiresAt")?.let { newDocData["tempPasswordExpiresAt"] = it }
                    oldSnap.getTimestamp("lockedUntil")?.let { newDocData["lockedUntil"] = it }
                }
                oldSnap.getTimestamp("lastLoginAt")?.let { newDocData["lastLoginAt"] = it }
                (sourceData["lastLoginClient"] as? String)?.takeIf { it.isNotBlank() }?.let {
                    newDocData["lastLoginClient"] = it
                }
                oldSnap.getTimestamp("deletedAt")?.let { newDocData["deletedAt"] = it }
                (sourceData["deletedBy"] as? String)?.takeIf { it.isNotBlank() }?.let {
                    newDocData["deletedBy"] = it
                }
                batch.set(db.collection("admin_accounts").document(newKey), newDocData)
                if (oldSnap.exists() && newKey != oldKey) {
                    batch.delete(oldRef)
                }
            }

            if (target.linkedUid.isNotBlank()) {
                val linkedRef = db.collection("admins").document(target.linkedUid)
                val linkedSnap = linkedRef.get().await()
                if (linkedSnap.exists()) {
                    if (passwordChanged) {
                        batch.delete(linkedRef)
                    } else {
                        batch.update(
                            linkedRef,
                            mapOf(
                                "accountKey" to newKey,
                                "username" to cleanUsername,
                                "displayName" to cleanDisplay,
                                "email" to cleanEmail,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            val actor = currentAdmin.effectiveUsername.ifBlank { PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME }.take(40)
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = actor,
                    targetAccountKey = newKey,
                    actionType = "ADMIN_CONFIGURED",
                    entityId = newKey,
                    summary = "Updated configuration for admin '$cleanUsername'",
                    details = "Username: @$cleanUsername, Display: $cleanDisplay${if (cleanEmail.isNotBlank()) ", Email: $cleanEmail" else ", Email: Any"}${if (passwordChanged) ", Password reset (session revoked)" else ""}",
                    oldValues = "username=${target.username},display=${target.displayName},email=${target.email},phone=${target.phone}",
                    newValues = "username=$cleanUsername,display=$cleanDisplay,email=$cleanEmail,phone=$cleanPhone"
                )
            )
            batch.commit().await()
            runCatching { refreshAdminAccounts() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setAdminActiveStatus(
        currentAdmin: AdminSession,
        target: AdminAccount,
        active: Boolean
    ): Result<Unit> = governance.setLifecycleStatus(
        currentAdmin = currentAdmin,
        target = target,
        newStatus = if (active) AdminAccountStatus.ACTIVE else AdminAccountStatus.INACTIVE
    ).also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun setAdminLifecycleStatus(
        currentAdmin: AdminSession,
        target: AdminAccount,
        newStatus: AdminAccountStatus
    ): Result<Unit> = governance.setLifecycleStatus(currentAdmin, target, newStatus)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun approvePendingAdmin(
        currentAdmin: AdminSession,
        target: AdminAccount,
        permissions: List<String> = AdminPermission.DEFAULT_STANDARD_KEYS
    ): Result<Unit> = governance.approvePendingAdmin(currentAdmin, target, permissions)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun rejectPendingAdmin(
        currentAdmin: AdminSession,
        target: AdminAccount,
        reason: String = ""
    ): Result<Unit> = governance.rejectPendingAdmin(currentAdmin, target, reason)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun resetAdminPassword(
        currentAdmin: AdminSession,
        target: AdminAccount,
        newPassword: String,
        superAdminPassword: String
    ): Result<Unit> = governance.resetPassword(currentAdmin, target, newPassword, superAdminPassword)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun generateTemporaryPassword(
        currentAdmin: AdminSession,
        target: AdminAccount,
        superAdminPassword: String
    ): Result<TemporaryPasswordResult> =
        governance.generateTemporaryPassword(currentAdmin, target, superAdminPassword)
            .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun updateAdminPermissions(
        currentAdmin: AdminSession,
        target: AdminAccount,
        permissions: List<String>,
        superAdminPassword: String
    ): Result<Unit> = governance.updatePermissions(currentAdmin, target, permissions, superAdminPassword)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun unlockAdminAccount(
        currentAdmin: AdminSession,
        target: AdminAccount
    ): Result<Unit> = governance.unlockAdminAccount(currentAdmin, target)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun softDeleteAdminAccount(
        currentAdmin: AdminSession,
        target: AdminAccount,
        superAdminPassword: String?
    ): Result<Unit> = governance.softDeleteAdmin(currentAdmin, target, superAdminPassword)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

    suspend fun deleteAdminAccount(
        currentAdmin: AdminSession,
        target: AdminAccount
    ): Result<Unit> = governance.softDeleteAdmin(currentAdmin, target, superAdminPassword = null)
        .also { if (it.isSuccess) runCatching { refreshAdminAccounts() } }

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
                val acct = doc.toSafeAdminAccount() ?: return@forEach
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
                val sess = doc.toSafeAdminSession() ?: return@forEach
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
        var path = "admin_accounts/${currentAdmin.accountKey}"
        return try {
            val uid = requireUserId()
            require(newPassword.length >= 6) { "New password must be at least 6 characters." }
            val snap = if (currentAdmin.isMainSuperAdmin) {
                AdminGovernanceService.resolveMasterBiswoDocument(db, currentAdmin.accountKey)
                    ?: db.collection("admin_accounts").document(currentAdmin.accountKey).get().await()
            } else {
                db.collection("admin_accounts").document(currentAdmin.accountKey).get().await()
            }
            val resolvedKey = snap.id.ifBlank { currentAdmin.accountKey }
            path = "admin_accounts/$resolvedKey"
            val account = snap.toSafeAdminAccount()
                ?: return Result.failure(IllegalStateException("Admin account not found."))

            if (!PasswordHasher.verifySecret(currentPassword, account.passwordHash, account.passwordSalt)) {
                return Result.failure(IllegalArgumentException("Current password is incorrect."))
            }

            val hashed = PasswordHasher.hashSecret(newPassword)
            val batch = db.batch()
            batch.update(
                db.collection("admin_accounts").document(resolvedKey),
                mapOf(
                    "passwordHash" to hashed.hash,
                    "passwordSalt" to hashed.salt,
                    "mustChangePassword" to false,
                    "tempPasswordExpiresAt" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = currentAdmin.effectiveUsername,
                    targetAccountKey = resolvedKey,
                    actionType = "PASSWORD_CHANGED",
                    entityId = resolvedKey,
                    summary = "Admin '${currentAdmin.effectiveUsername}' changed password",
                    details = "Password upgraded and hashed with Argon2id."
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
                    "adminUsername" to currentAdmin.effectiveUsername,
                    "actorUsername" to currentAdmin.effectiveUsername,
                    "targetAccountKey" to "shared_auth",
                    "actionType" to if (!newSharedKey.isNullOrBlank()) "SHARED_KEY_UPDATED" else "SETTINGS_UPDATED",
                    "entityType" to "SETTINGS",
                    "entityId" to "shared_auth",
                    "summary" to if (!newSharedKey.isNullOrBlank()) {
                        "Shared authentication key & workspace updated by ${currentAdmin.effectiveUsername}"
                    } else {
                        "Workspace settings updated by ${currentAdmin.effectiveUsername}"
                    },
                    "details" to "Workspace: ${workspaceName.trim()}, Currency: $cleanCurrency",
                    "clientInfo" to currentClientLabel(),
                    "result" to "SUCCESS",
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

    suspend fun fetchTrustedDeviceStatus(): Result<TrustedDeviceStatus> {
        val repo = trustedDevices ?: return Result.success(TrustedDeviceStatus.NoneRegistered)
        val email = auth.currentUser?.email.orEmpty().trim().lowercase()
        return repo.fetchStatus(email)
    }

    suspend fun bindCurrentDeviceAsTrusted(currentAdmin: AdminSession): Result<TrustedDeviceRecord> {
        if (!currentAdmin.isMainSuperAdmin) {
            return Result.failure(IllegalAccessException("Only the Main Super Admin can manage the trusted device."))
        }
        val repo = trustedDevices
            ?: return Result.failure(IllegalStateException("Device trust storage is unavailable."))
        val uid = requireUserId()
        val email = (auth.currentUser?.email ?: currentAdmin.email).trim().lowercase()
        return repo.bindCurrentDevice(uid, currentAdmin.effectiveUsername, email)
    }

    suspend fun revokeTrustedDevice(currentAdmin: AdminSession): Result<Unit> {
        if (!currentAdmin.isMainSuperAdmin) {
            return Result.failure(IllegalAccessException("Only the Main Super Admin can revoke the trusted device."))
        }
        val repo = trustedDevices
            ?: return Result.failure(IllegalStateException("Device trust storage is unavailable."))
        val uid = requireUserId()
        val res = repo.revokeTrustedDevice(uid, currentAdmin.effectiveUsername)
        if (res.isSuccess) clearLocalDeviceUnlock(uid)
        return res
    }

    suspend fun logSignOut(currentAdmin: AdminSession?) {
        val uid = auth.currentUser?.uid ?: return
        val username = currentAdmin?.effectiveUsername ?: auth.currentUser?.email ?: "admin"
        try {
            db.collection("activity_logs").document(UUID.randomUUID().toString()).set(
                AdminGovernanceService.auditPayload(
                    actorUid = uid,
                    actorUsername = username,
                    targetAccountKey = currentAdmin?.accountKey ?: uid,
                    actionType = "ADMIN_LOGOUT",
                    entityId = uid,
                    summary = "Admin $username signed out",
                    details = "Closed authenticated session."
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
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
