package com.example

import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.remote.AdminAccountListBuilder
import com.example.data.security.PasswordHasher
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class AdminSiteBlackBoxTest {

    private fun computeDashboardCounters(admins: List<AdminAccount>, showDeleted: Boolean): Map<String, Int> {
        val visible = admins.filterNot { it.isSoftDeleted && !showDeleted }
        val activeVisible = visible.filter { !it.isSoftDeleted }
        val total = activeVisible.size
        val active = activeVisible.count { it.statusEnum == AdminAccountStatus.ACTIVE && it.active }
        val pending = activeVisible.count { it.statusEnum == AdminAccountStatus.PENDING }
        val inactive = activeVisible.count {
            !(it.statusEnum == AdminAccountStatus.ACTIVE && it.active) && it.statusEnum != AdminAccountStatus.PENDING
        }
        return mapOf("total" to total, "active" to active, "pending" to pending, "inactive" to inactive)
    }

    private fun filterAdmins(
        admins: List<AdminAccount>,
        query: String = "",
        status: AdminAccountStatus? = null,
        permission: String? = null
    ): List<AdminAccount> {
        val q = query.trim()
        return admins.filter { acct ->
            val matchesQuery = q.isEmpty() ||
                acct.username.contains(q, ignoreCase = true) ||
                acct.displayName.contains(q, ignoreCase = true) ||
                acct.phone.contains(q, ignoreCase = true) ||
                acct.email.contains(q, ignoreCase = true)
            val matchesStatus = status == null || acct.statusEnum == status
            val matchesPerm = permission == null || permission in acct.effectivePermissions
            matchesQuery && matchesStatus && matchesPerm
        }
    }

    private fun paginate(items: List<AdminAccount>, page: Int, pageSize: Int = 6): List<AdminAccount> {
        val from = (page * pageSize).coerceAtMost(items.size)
        val to = (from + pageSize).coerceAtMost(items.size)
        return items.subList(from, to)
    }

    @Test
    fun dashboardCounters_alwaysBalanceEvenWithDesyncedLegacyActiveFlag() {
        val admins = listOf(
            AdminAccount(id = "biswo", accountKey = "biswo", username = "biswo.py", email = "biswoprakash337@gmail.com", role = AdminRole.SUPER_ADMIN.name, active = true),
            AdminAccount(id = "a1", accountKey = "a1", username = "active_one", active = true, status = "ACTIVE"),
            AdminAccount(id = "a2", accountKey = "a2", username = "pending_one", active = false, status = "PENDING"),
            AdminAccount(id = "a3", accountKey = "a3", username = "suspended_one", active = false, status = "SUSPENDED"),
            AdminAccount(id = "a4", accountKey = "a4", username = "desynced_one", active = false, status = "ACTIVE"),
            AdminAccount(id = "a5", accountKey = "a5", username = "deleted_one", active = false, status = "INACTIVE", deletedAt = Timestamp(Date()))
        )

        val counters = computeDashboardCounters(admins, showDeleted = false)
        assertEquals(5, counters["total"])
        assertEquals(2, counters["active"])
        assertEquals(1, counters["pending"])
        assertEquals(2, counters["inactive"])
        assertEquals(
            counters["total"],
            counters["active"]!! + counters["pending"]!! + counters["inactive"]!!
        )
    }

    @Test
    fun duplicateDetection_blocksMatchingUsernameAndCaseInsensitiveEmail() {
        val existing = listOf(
            AdminAccount(id = "admin_alpha", accountKey = "admin_alpha", username = "Admin Alpha", email = "alpha@example.com"),
            AdminAccount(id = "deleted_beta", accountKey = "deleted_beta", username = "beta", email = "beta@example.com", deletedAt = Timestamp(Date()))
        )

        val candidateUsername = "admin.alpha"
        val candidateKey = PicnicFinancialMath.normalizeAccountKey(candidateUsername)
        val usernameDup = existing.any {
            it.accountKey == candidateKey || PicnicFinancialMath.normalizeAccountKey(it.username) == candidateKey
        }
        assertTrue(usernameDup)

        val candidateEmail = "  ALPHA@Example.COM ".trim().lowercase()
        val emailDup = existing.any { it.email.trim().equals(candidateEmail, ignoreCase = true) }
        assertTrue(emailDup)

        val betaKey = PicnicFinancialMath.normalizeAccountKey("beta")
        val deletedUsernameConflict = existing.any {
            it.accountKey == betaKey || PicnicFinancialMath.normalizeAccountKey(it.username) == betaKey
        }
        assertTrue("Soft-deleted username must still be detected as reserved", deletedUsernameConflict)
    }

    @Test
    fun searchStatusPermissionAndPagination_returnExpectedSlices() {
        val standardAdmins = (1..9).map { idx ->
            AdminAccount(
                id = "adm_$idx",
                accountKey = "adm_$idx",
                username = "member_$idx",
                displayName = "Member $idx",
                email = "member$idx@example.com",
                phone = "900000000$idx",
                active = idx <= 6,
                status = when {
                    idx <= 6 -> AdminAccountStatus.ACTIVE.name
                    idx == 7 -> AdminAccountStatus.PENDING.name
                    else -> AdminAccountStatus.SUSPENDED.name
                },
                permissions = if (idx % 2 == 0) AdminPermission.READ_ONLY_KEYS else AdminPermission.DEFAULT_STANDARD_KEYS
            )
        }

        assertEquals(6, paginate(standardAdmins, page = 0).size)
        assertEquals(3, paginate(standardAdmins, page = 1).size)
        assertEquals(0, paginate(standardAdmins, page = 2).size)

        assertEquals(1, filterAdmins(standardAdmins, query = "9000000004").size)
        assertEquals(1, filterAdmins(standardAdmins, query = "MEMBER7@").size)
        assertEquals(6, filterAdmins(standardAdmins, status = AdminAccountStatus.ACTIVE).size)
        assertEquals(1, filterAdmins(standardAdmins, status = AdminAccountStatus.PENDING).size)
        assertEquals(2, filterAdmins(standardAdmins, status = AdminAccountStatus.SUSPENDED).size)
        assertEquals(5, filterAdmins(standardAdmins, permission = AdminPermission.MANAGE_PAYMENTS.key).size)
        assertTrue(filterAdmins(standardAdmins, query = "nonexistent-xyz").isEmpty())
    }

    @Test
    fun regularAdminRoleBoundary_blocksAdminManagementWhileBiswoRetainsAccess() {
        val superAdmin = AdminSession(
            uid = "biswo-uid",
            accountKey = "biswo",
            username = "biswo.py",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        val regularAdmin = AdminSession(
            uid = "user-uid",
            accountKey = "admin_dummy",
            username = "admin_dummy",
            email = "admin.dummy@example.com",
            role = AdminRole.ADMIN.name,
            permissions = AdminPermission.READ_ONLY_KEYS
        )
        assertTrue(PicnicFinancialMath.canManageAdmins(superAdmin, "biswo-uid"))
        assertFalse(PicnicFinancialMath.canManageAdmins(regularAdmin, "biswo-uid"))
        assertTrue(regularAdmin.effectivePermissions.contains(AdminPermission.VIEW_PLANS.key))
        assertFalse(regularAdmin.effectivePermissions.contains(AdminPermission.MANAGE_PAYMENTS.key))
    }

    @Test
    fun passwordResetFlow_invalidatesOldPasswordAndAcceptsNewStrongPassword() {
        val oldHash = PasswordHasher.hashSecret("OldPicnic#1")
        assertTrue(PasswordHasher.verifySecret("OldPicnic#1", oldHash.hash, oldHash.salt))

        val newPass = PasswordHasher.generateTemporaryPassword(16)
        assertEquals(null, PasswordHasher.validateStrongPassword(newPass))
        val newHash = PasswordHasher.hashSecret(newPass)
        assertFalse(PasswordHasher.verifySecret("OldPicnic#1", newHash.hash, newHash.salt))
        assertTrue(PasswordHasher.verifySecret(newPass, newHash.hash, newHash.salt))
    }

    @Test
    fun mixedCaseEmailBinding_matchesAuthorizedEmailAndRejectsWrongEmail() {
        val invited = AdminAccountListBuilder.parseAdminAccountFromMap(
            "admin_dummy",
            mapOf(
                "username" to "admin_dummy",
                "displayName" to "Dummy Admin",
                "email" to "admin.dummy@example.com",
                "status" to "ACTIVE"
            )
        )
        val mixedCaseToken = "Admin.Dummy@Example.COM".trim().lowercase()
        val wrongToken = "wrong.dummy@example.com".trim().lowercase()

        assertTrue(invited.email.equals(mixedCaseToken, ignoreCase = true))
        assertFalse(invited.email.equals(wrongToken, ignoreCase = true))
    }
}
