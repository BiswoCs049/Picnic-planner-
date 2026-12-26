package com.example

import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.remote.AdminAccountListBuilder
import com.example.data.remote.AdminGovernanceMigration
import com.example.data.remote.AdminGovernanceService
import com.example.data.security.PasswordHasher
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Date

class AdminSiteWhiteBoxTest {

    private fun readProjectFile(relativePath: String): String {
        val candidates = listOf(File(relativePath), File("..", relativePath))
        val file = candidates.firstOrNull { it.exists() }
            ?: error("Could not locate project file: $relativePath")
        return file.readText()
    }

    @Test
    fun mergeAccountsAndSessions_redactsSecretsDemotesSpoofedSuperAdminAndDropsBlankRecords() {
        val rawAccounts = listOf(
            AdminAccount(id = "", accountKey = "", username = "", email = ""),
            AdminAccount(
                id = "spoof",
                accountKey = "spoof",
                username = "spoof_admin",
                email = "spoof@example.com",
                role = AdminRole.SUPER_ADMIN.name,
                passwordHash = "argon2id\$2\$16384\$1\$SUPER_SECRET_HASH",
                passwordSalt = "SUPER_SECRET_SALT",
                active = true
            ),
            AdminAccount(
                id = "biswo",
                accountKey = "biswo",
                username = "biswo.py",
                email = "biswoprakash337@gmail.com",
                role = AdminRole.ADMIN.name,
                passwordHash = "argon2id\$2\$16384\$1\$BISWO_HASH",
                passwordSalt = "BISWO_SALT",
                active = false,
                status = AdminAccountStatus.INACTIVE.name
            ),
            AdminAccount(
                id = "soft_del",
                accountKey = "soft_del",
                username = "soft_del",
                email = "soft@example.com",
                deletedAt = Timestamp(Date())
            )
        )
        val rawSessions = listOf(
            AdminSession(id = "", uid = "", username = "invalid"),
            AdminSession(id = "uid-spoof", uid = "uid-spoof", accountKey = "spoof", username = "spoof_admin", email = "spoof@example.com"),
            AdminSession(id = "uid-alok", uid = "uid-alok", accountKey = "alokkumar", username = "AlokKumar", email = "alokkumar@example.com"),
            AdminSession(id = "uid-orphan", uid = "uid-orphan", accountKey = "", username = "orphan.user", email = "ORPHAN@EXAMPLE.COM")
        )

        val mergedWithDeleted = AdminAccountListBuilder.mergeAccountsAndSessions(rawAccounts, rawSessions, includeSoftDeleted = true)
        assertEquals("biswo", mergedWithDeleted.first().accountKey)
        assertEquals(AdminRole.SUPER_ADMIN, mergedWithDeleted.first().roleEnum)
        assertTrue(mergedWithDeleted.first().active)
        assertEquals(AdminAccountStatus.ACTIVE, mergedWithDeleted.first().statusEnum)
        assertEquals("HASHED", mergedWithDeleted.first().passwordHash)
        assertEquals("SALTED", mergedWithDeleted.first().passwordSalt)

        val spoof = mergedWithDeleted.first { it.accountKey == "spoof" }
        assertEquals(AdminRole.ADMIN.name, spoof.role)
        assertEquals("uid-spoof", spoof.linkedUid)
        assertEquals("HASHED", spoof.passwordHash)
        assertEquals("SALTED", spoof.passwordSalt)
        assertFalse(spoof.passwordHash.contains("SUPER_SECRET"))

        assertTrue("Legacy AlokKumar orphan must be excluded", mergedWithDeleted.none { it.accountKey.contains("alokkumar") })
        val orphan = mergedWithDeleted.first { it.linkedUid == "uid-orphan" }
        assertEquals("orphan_user", orphan.accountKey)
        assertEquals("orphan@example.com", orphan.email)

        val withoutDeleted = AdminAccountListBuilder.mergeAccountsAndSessions(rawAccounts, rawSessions, includeSoftDeleted = false)
        assertTrue(withoutDeleted.none { it.accountKey == "soft_del" })
    }

    @Test
    fun mergeAccountsAndSessions_deduplicatesCaseInsensitiveAccountKeys() {
        val dup1 = AdminAccount(id = "ravi", accountKey = "ravi", username = "ravi", displayName = "Ravi Primary")
        val dup2 = AdminAccount(id = "RAVI", accountKey = "RAVI", username = "RAVI", displayName = "Ravi Duplicate")
        val merged = AdminAccountListBuilder.mergeAccountsAndSessions(listOf(dup1, dup2), emptyList())
        assertEquals(1, merged.size)
        assertEquals("Ravi Primary", merged.first().displayName)
    }

    @Test
    fun parseTimestampPermissionsBooleanAndLong_handleEveryLegacyBranch() {
        val ts = AdminAccountListBuilder.parseTimestamp(1_700_000_000L)
        assertEquals(1_700_000_000L, ts?.seconds)
        val msTs = AdminAccountListBuilder.parseTimestamp(1_700_000_000_000L)
        assertEquals(1_700_000_000L, msTs?.seconds)
        val mapTs = AdminAccountListBuilder.parseTimestamp(mapOf("_seconds" to 1_700_000_050L, "_nanoseconds" to 100))
        assertEquals(1_700_000_050L, mapTs?.seconds)
        assertNull(AdminAccountListBuilder.parseTimestamp(0L))
        assertNull(AdminAccountListBuilder.parseTimestamp("not-a-timestamp"))

        assertEquals(listOf("view_plans"), AdminAccountListBuilder.parsePermissions(mapOf("view_plans" to true, "manage_plans" to false)))
        assertEquals(listOf("a", "b"), AdminAccountListBuilder.parsePermissions(" a , b , "))
        assertEquals(listOf("x"), AdminAccountListBuilder.parsePermissions(listOf("x", "", null)))
        assertNull(AdminAccountListBuilder.parsePermissions(42))

        assertTrue(AdminAccountListBuilder.parseBoolean("yes", false))
        assertFalse(AdminAccountListBuilder.parseBoolean("0", true))
        assertTrue(AdminAccountListBuilder.parseBoolean(1, false))
        assertTrue(AdminAccountListBuilder.parseBoolean("unknown", true))

        assertEquals(7L, AdminAccountListBuilder.parseLong("7", 1L))
        assertEquals(9L, AdminAccountListBuilder.parseLong(9, 1L))
        assertEquals(3L, AdminAccountListBuilder.parseLong("bad", 3L))
    }

    @Test
    fun auditPayload_truncatesOversizedFieldsAndMarksDenials() {
        val payload = AdminGovernanceService.auditPayload(
            actorUid = "uid-1",
            actorUsername = "u".repeat(80),
            targetAccountKey = "t".repeat(90),
            actionType = "HIGH_RISK_CONFIRM_FAILED",
            entityId = "e".repeat(150),
            summary = "s".repeat(250),
            details = "d".repeat(600),
            oldValues = "o".repeat(600),
            newValues = "n".repeat(600),
            result = "DENIED"
        )
        assertEquals(40, (payload["adminUsername"] as String).length)
        assertEquals(40, (payload["actorUsername"] as String).length)
        assertEquals(60, (payload["targetAccountKey"] as String).length)
        assertEquals(128, (payload["entityId"] as String).length)
        assertEquals(200, (payload["summary"] as String).length)
        assertEquals(500, (payload["details"] as String).length)
        assertEquals(500, (payload["oldValues"] as String).length)
        assertEquals(500, (payload["newValues"] as String).length)
        assertEquals("DENIED", payload["result"])
    }

    @Test
    fun firestoreRules_enforceZeroTrustCaseInsensitiveEmailAndAuditImmutability() {
        val rules = readProjectFile("firestore.rules")

        assertTrue("Global default deny required", rules.contains("match /{document=**}") && rules.contains("allow read, write: if false;"))
        assertTrue("Master super admin email must be lowercased", rules.contains("request.auth.token.email.lower() == 'biswoprakash337@gmail.com'"))

        val listBlock = rules.substringAfter("allow list: if isMainSuperAdmin() ||").substringBefore("allow create:")
        assertTrue(
            "admin_accounts allow list must normalize resource.data.email to lowercase",
            listBlock.contains("resource.data.email.lower() == request.auth.token.email.lower()")
        )
        assertTrue(
            "admin_accounts allow get must normalize resource.data.email to lowercase",
            rules.contains("(resource.data.email == '' || resource.data.email.lower() == request.auth.token.email.lower())")
        )
        assertTrue(
            "admin_accounts allow delete must protect biswo and self",
            rules.contains("existing().linkedUid != request.auth.uid") && rules.contains("!isBiswoAccount(existing())")
        )
        assertTrue(
            "admins delete must protect biswo and self",
            rules.contains("uid != request.auth.uid") && rules.contains("!isBiswoAccount(existing())")
        )
        assertTrue(
            "activity_logs must be strictly immutable",
            rules.substringAfter("match /activity_logs/{logId}").contains("allow update, delete: if false;")
        )
    }

    @Test
    fun adminUiSource_masksPasswordsAndBalancesStatusCounters() {
        val screen = readProjectFile("app/src/main/java/com/example/ui/screens/AdminManagementScreen.kt")
        val dialogs = readProjectFile("app/src/main/java/com/example/ui/screens/AdminDashboardDialogs.kt")

        assertTrue(screen.contains("PasswordHasher.MASKED_PASSWORD_DISPLAY"))
        assertFalse("UI must never render raw passwordHash", screen.contains("account.passwordHash"))
        assertFalse("UI must never render raw passwordSalt", screen.contains("account.passwordSalt"))
        assertTrue(
            "inactiveCount must capture desynced active==false accounts so buckets sum to total",
            screen.contains("!(it.statusEnum == AdminAccountStatus.ACTIVE && it.active) && it.statusEnum != AdminAccountStatus.PENDING")
        )
        assertTrue(dialogs.contains("PasswordVisualTransformation()"))
        assertFalse("Dialogs must never render raw passwordHash", dialogs.contains("target.passwordHash"))
    }

    @Test
    fun passwordHasher_rejectsMalformedArgon2idStrings() {
        val salt = "dGVzdHNhbHQxMjM0NTY="
        assertFalse(PasswordHasher.verifySecret("Password1", "argon2id\$2\$16384", salt))
        assertFalse(PasswordHasher.verifySecret("Password1", "argon2id\$notanint\$16384\$1\$abcd", salt))
        assertFalse(PasswordHasher.verifySecret("Password1", "argon2id\$2\$bad\$1\$abcd", salt))
        assertFalse(PasswordHasher.verifySecret("Password1", "argon2id\$2\$16384\$bad\$abcd", salt))
    }

    @Test
    fun migrationSessionBackfill_preservesExistingValuesAndFillsMissing() {
        val patch = AdminGovernanceMigration.computeAdditiveSessionBackfill(
            mapOf("uid" to "u1", "permissions" to listOf("view_plans")),
            isMasterSuperAdmin = false
        )
        assertFalse(patch.containsKey("permissions"))
        assertEquals(1L, patch["sessionVersion"])
        assertEquals(false, patch["mustChangePassword"])
    }
}
