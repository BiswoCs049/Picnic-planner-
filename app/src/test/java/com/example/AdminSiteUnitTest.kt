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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AdminSiteUnitTest {

    @Test
    fun adminRoleAndStatusEnums_parseDefensivelyWithFallbacks() {
        assertEquals(AdminRole.SUPER_ADMIN, AdminRole.fromRaw("SUPER_ADMIN"))
        assertEquals(AdminRole.ADMIN, AdminRole.fromRaw("ADMIN"))
        assertEquals(AdminRole.ADMIN, AdminRole.fromRaw("UNKNOWN_ROLE"))
        assertEquals(AdminRole.ADMIN, AdminRole.fromRaw(null))

        assertEquals(AdminAccountStatus.ACTIVE, AdminAccountStatus.fromRaw("active", false))
        assertEquals(AdminAccountStatus.PENDING, AdminAccountStatus.fromRaw("PENDING", true))
        assertEquals(AdminAccountStatus.SUSPENDED, AdminAccountStatus.fromRaw("suspended", true))
        assertEquals(AdminAccountStatus.REJECTED, AdminAccountStatus.fromRaw("REJECTED", true))
        assertEquals(AdminAccountStatus.INACTIVE, AdminAccountStatus.fromRaw("INACTIVE", true))
        assertEquals(AdminAccountStatus.ACTIVE, AdminAccountStatus.fromRaw(null, true))
        assertEquals(AdminAccountStatus.INACTIVE, AdminAccountStatus.fromRaw(null, false))
    }

    @Test
    fun adminPermissionNormalization_filtersInvalidDeduplicatesAndGrantsAllToSuperAdmin() {
        val superPerms = AdminPermission.normalizeList(listOf("view_plans"), isSuperAdmin = true)
        assertEquals(AdminPermission.ALL_KEYS, superPerms)

        val defaultPerms = AdminPermission.normalizeList(null, isSuperAdmin = false)
        assertEquals(AdminPermission.DEFAULT_STANDARD_KEYS, defaultPerms)

        val filtered = AdminPermission.normalizeList(
            listOf("view_plans", "view_plans", "hacked_perm", "manage_payments", ""),
            isSuperAdmin = false
        )
        assertEquals(listOf("view_plans", "manage_payments"), filtered)
        assertTrue(AdminPermission.READ_ONLY_KEYS.all { it.startsWith("view_") })
    }

    @Test
    fun masterSuperAdminAndRbacHelpers_identifyBiswoCaseInsensitively() {
        assertTrue(PicnicFinancialMath.isMasterSuperAdminEmail("biswoprakash337@gmail.com"))
        assertTrue(PicnicFinancialMath.isMasterSuperAdminEmail("  BiSwOpRaKaSh337@GMAIL.COM "))
        assertFalse(PicnicFinancialMath.isMasterSuperAdminEmail("other@example.com"))
        assertFalse(PicnicFinancialMath.isMasterSuperAdminEmail(null))

        assertTrue(PicnicFinancialMath.isMasterSuperAdmin("", "biswo.py", ""))
        assertTrue(PicnicFinancialMath.isMasterSuperAdmin("", "BISWO", ""))
        assertTrue(PicnicFinancialMath.isMasterSuperAdmin("", "", "biswo1234"))
        assertFalse(PicnicFinancialMath.isMasterSuperAdmin("admin.dummy@example.com", "admin_dummy", "admin_dummy"))

        val biswoSession = AdminSession(
            uid = "biswo-uid",
            accountKey = "biswo",
            username = "biswo.py",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        val regularAdmin = AdminSession(
            uid = "regular-uid",
            accountKey = "ravi",
            username = "ravi",
            email = "ravi@example.com",
            role = AdminRole.ADMIN.name
        )
        val spoofedSuper = AdminSession(
            uid = "spoof-uid",
            accountKey = "spoof",
            username = "spoof",
            email = "spoof@example.com",
            role = AdminRole.SUPER_ADMIN.name
        )

        assertTrue(PicnicFinancialMath.canManageAdmins(biswoSession, "stale-other-uid"))
        assertFalse(PicnicFinancialMath.canManageAdmins(regularAdmin, "biswo-uid"))
        assertFalse(PicnicFinancialMath.canManageAdmins(spoofedSuper, "biswo-uid"))
        assertTrue(PicnicFinancialMath.canManageAdmins(spoofedSuper, "spoof-uid"))
    }

    @Test
    fun normalizeAccountKey_stripsSpecialCharactersAndLowercases() {
        assertEquals("biswo_py", PicnicFinancialMath.normalizeAccountKey("  Biswo.Py "))
        assertEquals("admin_dummy-01", PicnicFinancialMath.normalizeAccountKey("Admin.Dummy-01"))
        assertEquals("user_name", PicnicFinancialMath.normalizeAccountKey("User@Name"))
    }

    @Test
    fun adminAccountComputedProperties_handleLockoutExpiryAndSoftDelete() {
        val now = System.currentTimeMillis()
        val lockedAccount = AdminAccount(
            id = "locked",
            accountKey = "locked",
            username = "locked",
            passwordHash = "argon2id\$2\$16384\$1\$dummyhashvalue123456",
            passwordSalt = "dummysalt123456",
            lockedUntil = Timestamp(Date(now + 60_000L))
        )
        assertTrue(lockedAccount.isLockedNow)
        assertTrue(lockedAccount.isPasswordSet)

        val expiredLock = lockedAccount.copy(lockedUntil = Timestamp(Date(now - 60_000L)))
        assertFalse(expiredLock.isLockedNow)

        val expiredTemp = lockedAccount.copy(
            mustChangePassword = true,
            tempPasswordExpiresAt = Timestamp(Date(now - 1_000L))
        )
        assertTrue(expiredTemp.isTempPasswordExpired)

        val validTemp = lockedAccount.copy(
            mustChangePassword = true,
            tempPasswordExpiresAt = Timestamp(Date(now + 3_600_000L))
        )
        assertFalse(validTemp.isTempPasswordExpired)

        val deletedActive = lockedAccount.copy(
            active = true,
            status = AdminAccountStatus.ACTIVE.name,
            deletedAt = Timestamp(Date(now))
        )
        assertTrue(deletedActive.isSoftDeleted)
        assertEquals(AdminAccountStatus.INACTIVE, deletedActive.statusEnum)
    }

    @Test
    fun passwordHasher_argon2idAndLegacyPbkdf2VerifyCorrectly() {
        val argon = PasswordHasher.hashSecret("Picnic#2026")
        assertTrue(argon.hash.startsWith("argon2id$"))
        assertFalse(PasswordHasher.needsRehash(argon.hash))
        assertTrue(PasswordHasher.verifySecret("Picnic#2026", argon.hash, argon.salt))
        assertFalse(PasswordHasher.verifySecret("Wrong#2026", argon.hash, argon.salt))
        assertFalse(PasswordHasher.verifySecret("", argon.hash, argon.salt))
        assertFalse(PasswordHasher.verifySecret("Picnic#2026", "", argon.salt))

        val legacy = PasswordHasher.hashLegacyPbkdf2ForTest("LegacyPass123")
        assertTrue(PasswordHasher.needsRehash(legacy.hash))
        assertTrue(PasswordHasher.verifySecret("LegacyPass123", legacy.hash, legacy.salt))
        assertFalse(PasswordHasher.verifySecret("WrongLegacy123", legacy.hash, legacy.salt))

        assertNotNull(PasswordHasher.validateStrongPassword("short1A"))
        assertNotNull(PasswordHasher.validateStrongPassword("alllowercase1"))
        assertNotNull(PasswordHasher.validateStrongPassword("ALLUPPERCASE1"))
        assertNotNull(PasswordHasher.validateStrongPassword("NoDigitsHere"))
        assertNull(PasswordHasher.validateStrongPassword("StrongPass1"))

        val temp1 = PasswordHasher.generateTemporaryPassword(16)
        val temp2 = PasswordHasher.generateTemporaryPassword(16)
        assertEquals(16, temp1.length)
        assertNotEquals(temp1, temp2)
        assertNull(PasswordHasher.validateStrongPassword(temp1))
    }

    @Test
    fun parseAdminAccountFromMap_infersActiveFromStatusWhenActiveMissing() {
        val suspended = AdminAccountListBuilder.parseAdminAccountFromMap(
            "susp_1",
            mapOf(
                "username" to "susp_user",
                "displayName" to "Suspended User",
                "email" to "  Susp.User@Example.COM ",
                "status" to "SUSPENDED",
                "permissions" to "view_plans, manage_plans"
            )
        )
        assertEquals("susp_1", suspended.accountKey)
        assertEquals("susp.user@example.com", suspended.email)
        assertFalse("Suspended account missing 'active' must default to false", suspended.active)
        assertEquals(AdminAccountStatus.SUSPENDED, suspended.statusEnum)
        assertEquals(listOf("view_plans", "manage_plans"), suspended.permissions)

        val pending = AdminAccountListBuilder.parseAdminAccountFromMap(
            "pend_1",
            mapOf("username" to "pend_user", "status" to "PENDING")
        )
        assertFalse("Pending account missing 'active' must default to false", pending.active)
        assertEquals(AdminAccountStatus.PENDING, pending.statusEnum)

        val legacyActive = AdminAccountListBuilder.parseAdminAccountFromMap(
            "act_1",
            mapOf("username" to "act_user")
        )
        assertTrue(legacyActive.active)
        assertEquals(AdminAccountStatus.ACTIVE, legacyActive.statusEnum)
    }

    @Test
    fun computeAdditiveAccountBackfill_normalizesEmailAndIsIdempotent() {
        val raw = mapOf<String, Any?>(
            "username" to "admin_one",
            "email" to "  Admin.One@Example.com ",
            "active" to true
        )
        val patch = AdminGovernanceMigration.computeAdditiveAccountBackfill(raw, isMasterSuperAdmin = false, docId = "admin_one")
        assertEquals("admin_one", patch["accountKey"])
        assertEquals("admin.one@example.com", patch["email"])
        assertEquals("ACTIVE", patch["status"])
        assertEquals(AdminPermission.DEFAULT_STANDARD_KEYS, patch["permissions"])
        assertEquals(1L, patch["sessionVersion"])
        assertEquals(0, patch["failedAttempts"])
        assertEquals(false, patch["mustChangePassword"])

        val merged = raw.toMutableMap().apply { putAll(patch) }
        val secondPatch = AdminGovernanceMigration.computeAdditiveAccountBackfill(merged, isMasterSuperAdmin = false, docId = "admin_one")
        assertTrue("Migration backfill must be idempotent", secondPatch.isEmpty())
    }
}
