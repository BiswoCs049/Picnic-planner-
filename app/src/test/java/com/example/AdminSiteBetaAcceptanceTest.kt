package com.example

import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.remote.AdminAccountListBuilder
import com.example.data.remote.AdminGovernanceMigration
import com.example.data.security.PasswordHasher
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AdminSiteBetaAcceptanceTest {

    @Test
    fun fullAdminLifecycleJourney_fromBootstrapToOnboardingEditDeactivateReactivateAndSoftDelete() {
        // 1. Super Admin session unlocks and manages workspace even if superAdminUid is stale
        val biswoSession = AdminSession(
            uid = "biswo-uid-prod",
            accountKey = "biswo",
            username = "biswo.py",
            displayName = "biswo.py",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name,
            permissions = AdminPermission.ALL_KEYS
        )
        assertTrue(PicnicFinancialMath.canManageAdmins(biswoSession, "old-uid"))

        // 2. Super Admin creates an email-bound dummy admin
        val initialHash = PasswordHasher.hashSecret("PicnicInit#1")
        val createdMap = mapOf<String, Any?>(
            "accountKey" to "admin_dummy",
            "username" to "admin_dummy",
            "displayName" to "Alex Field Admin",
            "phone" to "9876543210",
            "email" to "  Admin.Dummy@Example.com ",
            "role" to AdminRole.ADMIN.name,
            "passwordHash" to initialHash.hash,
            "passwordSalt" to initialHash.salt,
            "active" to true,
            "status" to AdminAccountStatus.ACTIVE.name,
            "permissions" to AdminPermission.DEFAULT_STANDARD_KEYS,
            "sessionVersion" to 1L
        )
        val createdAcct = AdminAccountListBuilder.parseAdminAccountFromMap("admin_dummy", createdMap)
        assertEquals("admin.dummy@example.com", createdAcct.email)
        assertEquals(AdminAccountStatus.ACTIVE, createdAcct.statusEnum)
        assertTrue(PasswordHasher.verifySecret("PicnicInit#1", createdAcct.passwordHash, createdAcct.passwordSalt))

        // 3. Wrong Google account is rejected; mixed-case authorized email matches
        assertFalse(createdAcct.email.equals("wrong.dummy@example.com", ignoreCase = true))
        val normalizedToken = "Admin.Dummy@EXAMPLE.com".trim().lowercase()
        assertTrue(createdAcct.email.equals(normalizedToken, ignoreCase = true))

        // 4. Merged list redacts password secrets, keeps biswo first, and links session
        val biswoAcct = AdminAccount(
            id = "biswo",
            accountKey = "biswo",
            username = "biswo.py",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name,
            passwordHash = "argon2id\$2\$16384\$1\$BISWOSECRET",
            passwordSalt = "BISWOSALT"
        )
        val linkedSession = AdminSession(
            id = "admin-dummy-uid",
            uid = "admin-dummy-uid",
            accountKey = "admin_dummy",
            username = "admin_dummy",
            displayName = "Alex Field Admin",
            email = normalizedToken,
            role = AdminRole.ADMIN.name,
            permissions = AdminPermission.DEFAULT_STANDARD_KEYS,
            sessionVersion = 1L
        )
        val listAfterLogin = AdminAccountListBuilder.mergeAccountsAndSessions(
            listOf(createdAcct, biswoAcct),
            listOf(biswoSession, linkedSession)
        )
        assertEquals(2, listAfterLogin.size)
        assertEquals("biswo", listAfterLogin[0].accountKey)
        assertEquals("admin_dummy", listAfterLogin[1].accountKey)
        assertEquals("admin-dummy-uid", listAfterLogin[1].linkedUid)
        assertEquals("HASHED", listAfterLogin[1].passwordHash)
        assertEquals("SALTED", listAfterLogin[1].passwordSalt)

        // 5. Regular admin is strictly blocked from managing admins
        assertFalse(PicnicFinancialMath.canManageAdmins(linkedSession, biswoSession.uid))

        // 6. Super Admin deactivates then reactivates admin_dummy (sessionVersion increments on deactivation)
        val deactivated = createdAcct.copy(
            active = false,
            status = AdminAccountStatus.INACTIVE.name,
            sessionVersion = createdAcct.sessionVersion + 1L
        )
        assertEquals(AdminAccountStatus.INACTIVE, deactivated.statusEnum)
        assertEquals(2L, deactivated.sessionVersion)

        val reactivated = deactivated.copy(active = true, status = AdminAccountStatus.ACTIVE.name)
        assertEquals(AdminAccountStatus.ACTIVE, reactivated.statusEnum)

        // 7. Super Admin soft-deletes admin_dummy; hidden from active list, preserved for audit
        val softDeleted = reactivated.copy(
            active = false,
            status = AdminAccountStatus.INACTIVE.name,
            deletedAt = Timestamp(Date()),
            deletedBy = "biswo.py",
            sessionVersion = reactivated.sessionVersion + 1L
        )
        val activeOnlyList = AdminAccountListBuilder.mergeAccountsAndSessions(
            listOf(biswoAcct, softDeleted),
            listOf(biswoSession),
            includeSoftDeleted = false
        )
        assertEquals(1, activeOnlyList.size)
        val fullAuditList = AdminAccountListBuilder.mergeAccountsAndSessions(
            listOf(biswoAcct, softDeleted),
            listOf(biswoSession),
            includeSoftDeleted = true
        )
        assertEquals(2, fullAuditList.size)
        assertTrue(fullAuditList[1].isSoftDeleted)
        assertEquals("biswo.py", fullAuditList[1].deletedBy)

        // 8. Idempotent migration leaves soft-deleted record clean without wiping audit fields
        val backfillPatch = AdminGovernanceMigration.computeAdditiveAccountBackfill(
            mapOf("username" to "admin_dummy", "deletedAt" to softDeleted.deletedAt, "active" to false),
            isMasterSuperAdmin = false,
            docId = "admin_dummy"
        )
        assertEquals("INACTIVE", backfillPatch["status"])
        assertEquals("admin_dummy", backfillPatch["accountKey"])
    }
}
