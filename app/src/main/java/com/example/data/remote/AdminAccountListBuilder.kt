package com.example.data.remote

import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath

/**
 * Pure helper that merges `admin_accounts` records with `admins` session documents so
 * no non-super admin can ever disappear due to missing/orphaned records, blank keys,
 * or inconsistent casing.
 */
object AdminAccountListBuilder {

    fun mergeAccountsAndSessions(
        accounts: List<AdminAccount>,
        sessions: List<AdminSession>,
        includeSoftDeleted: Boolean = true
    ): List<AdminAccount> {
        val activeSessions = sessions.filter { it.uid.isNotBlank() || it.id.isNotBlank() }

        val sessionsByKey = mutableMapOf<String, AdminSession>()
        val sessionsByEmail = mutableMapOf<String, AdminSession>()
        activeSessions.forEach { raw ->
            val uid = raw.uid.ifBlank { raw.id }
            val session = raw.copy(uid = uid)
            val normKey = session.accountKey.trim().lowercase()
            if (normKey.isNotBlank()) sessionsByKey.putIfAbsent(normKey, session)
            val normEmail = session.email.trim().lowercase()
            if (normEmail.isNotBlank()) sessionsByEmail.putIfAbsent(normEmail, session)
        }

        val matchedKeys = mutableSetOf<String>()
        val matchedUids = mutableSetOf<String>()

        val normalizedAccounts = accounts.mapNotNull { raw ->
            val resolvedKey = raw.accountKey.ifBlank { raw.id }.trim()
            if (resolvedKey.isBlank() && raw.username.isBlank() && raw.email.isBlank()) return@mapNotNull null

            val normKey = resolvedKey.lowercase()
            val normEmail = raw.email.trim().lowercase()
            val matchedSession = sessionsByKey[normKey]
                ?: if (normEmail.isNotBlank()) sessionsByEmail[normEmail] else null

            if (normKey.isNotBlank()) matchedKeys.add(normKey)
            if (raw.linkedUid.isNotBlank()) matchedUids.add(raw.linkedUid)
            if (matchedSession != null) matchedUids.add(matchedSession.uid)

            if (!includeSoftDeleted && raw.isSoftDeleted) return@mapNotNull null

            val effectiveLinkedUid = raw.linkedUid.ifBlank { matchedSession?.uid.orEmpty() }
            val redactedHash = if (raw.passwordHash.isNotBlank()) "HASHED" else ""
            val redactedSalt = if (raw.passwordSalt.isNotBlank()) "SALTED" else ""

            if (PicnicFinancialMath.isMasterSuperAdmin(raw.email, raw.username, resolvedKey)) {
                raw.copy(
                    id = raw.id.ifBlank { resolvedKey },
                    accountKey = resolvedKey,
                    username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
                    displayName = if (raw.displayName.isNotBlank() && raw.displayName != "Chief Organizer") {
                        raw.displayName
                    } else {
                        PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
                    },
                    role = AdminRole.SUPER_ADMIN.name,
                    status = AdminAccountStatus.ACTIVE.name,
                    active = true,
                    permissions = AdminPermission.ALL_KEYS,
                    linkedUid = effectiveLinkedUid,
                    passwordHash = redactedHash,
                    passwordSalt = redactedSalt
                )
            } else if (resolvedKey != "super_dummy" && resolvedKey != "superadmin") {
                raw.copy(
                    id = raw.id.ifBlank { resolvedKey },
                    accountKey = resolvedKey,
                    username = raw.username.ifBlank { resolvedKey },
                    displayName = raw.displayName.ifBlank { raw.username.ifBlank { resolvedKey } },
                    role = AdminRole.ADMIN.name,
                    linkedUid = effectiveLinkedUid,
                    passwordHash = redactedHash,
                    passwordSalt = redactedSalt
                )
            } else {
                raw.copy(
                    id = raw.id.ifBlank { resolvedKey },
                    accountKey = resolvedKey,
                    username = raw.username.ifBlank { resolvedKey },
                    linkedUid = effectiveLinkedUid,
                    passwordHash = redactedHash,
                    passwordSalt = redactedSalt
                )
            }
        }

        // Synthesize records for orphaned active admin sessions missing an `admin_accounts` doc
        val synthesizedOrphans = activeSessions.mapNotNull { raw ->
            val uid = raw.uid.ifBlank { raw.id }
            val candidateKey = raw.accountKey.trim().ifBlank {
                PicnicFinancialMath.normalizeAccountKey(raw.username)
            }.ifBlank { "uid_${uid.take(24)}" }
            val normKey = candidateKey.lowercase()
            if (uid in matchedUids || normKey in matchedKeys) return@mapNotNull null

            val isMaster = PicnicFinancialMath.isMasterSuperAdmin(raw.email, raw.username, candidateKey)
            val slug = (raw.username + candidateKey + raw.displayName + raw.email)
                .lowercase().replace(Regex("[^a-z0-9]"), "")
            if (slug.contains("alokkumar") && !isMaster) return@mapNotNull null

            matchedUids.add(uid)
            matchedKeys.add(normKey)

            AdminAccount(
                id = candidateKey,
                accountKey = candidateKey,
                username = if (isMaster) PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME else raw.username.ifBlank { candidateKey },
                displayName = if (isMaster) {
                    PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME
                } else {
                    raw.displayName.ifBlank { raw.username.ifBlank { candidateKey } }
                },
                email = raw.email.trim().lowercase(),
                role = if (isMaster) AdminRole.SUPER_ADMIN.name else AdminRole.ADMIN.name,
                active = true,
                status = AdminAccountStatus.ACTIVE.name,
                permissions = if (isMaster) AdminPermission.ALL_KEYS else AdminPermission.normalizeList(raw.permissions, false),
                mustChangePassword = raw.mustChangePassword,
                sessionVersion = raw.sessionVersion.coerceAtLeast(1L),
                linkedUid = uid,
                createdByUsername = if (isMaster) PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME else "session",
                createdAt = raw.createdAt,
                updatedAt = raw.updatedAt
            )
        }

        return (normalizedAccounts + synthesizedOrphans)
            .distinctBy { it.accountKey.ifBlank { it.id }.lowercase() }
            .sortedWith(
                compareByDescending<AdminAccount> {
                    PicnicFinancialMath.isMasterSuperAdmin(it.email, it.username, it.accountKey)
                }
                    .thenByDescending { it.roleEnum == AdminRole.SUPER_ADMIN }
                    .thenBy { it.isSoftDeleted }
                    .thenBy { it.username.lowercase() }
            )
    }
}
