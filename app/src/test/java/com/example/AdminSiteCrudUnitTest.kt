package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.SharedAuthSettings
import com.example.data.remote.AdminAccountListBuilder
import com.example.data.remote.AdminGovernanceMigration
import com.example.data.security.PasswordHasher
import com.example.ui.screens.AdminManagementScreen
import com.example.ui.theme.AppTheme
import com.example.ui.theme.PicnicPlannerTheme
import com.example.ui.viewmodel.computeWorkspaceState
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

/**
 * Focused unit & Robolectric UI tests exclusively for the Admin Management site
 * covering visibility of all non-super admins and full CRUD operations performed
 * by Master Super Admin `biswo.py` against other admins.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdminSiteCrudUnitTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun biswoSession(superAdminUid: String = "uid_biswo"): AdminSession = AdminSession(
        id = superAdminUid,
        uid = superAdminUid,
        accountKey = PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
        username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
        displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
        email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
        role = AdminRole.SUPER_ADMIN.name,
        permissions = AdminPermission.ALL_KEYS,
        sessionVersion = 1L
    )

    private fun biswoAccount(uid: String = "uid_biswo"): AdminAccount = AdminAccount(
        id = PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
        accountKey = PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
        username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
        displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
        email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
        role = AdminRole.SUPER_ADMIN.name,
        passwordHash = "secret_hash_biswo_123456",
        passwordSalt = "salt_biswo_1234",
        active = true,
        status = AdminAccountStatus.ACTIVE.name,
        permissions = AdminPermission.ALL_KEYS,
        linkedUid = uid,
        createdByUsername = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
        createdAt = Timestamp.now()
    )

    private fun sampleOtherAdmin(
        key: String,
        displayName: String = key.replaceFirstChar { it.uppercase() },
        email: String = "$key@example.com",
        phone: String = "9876543210",
        status: AdminAccountStatus = AdminAccountStatus.ACTIVE,
        active: Boolean = status == AdminAccountStatus.ACTIVE,
        linkedUid: String = "uid_$key",
        lockedUntil: Timestamp? = null,
        deletedAt: Timestamp? = null,
        perms: List<String> = AdminPermission.DEFAULT_STANDARD_KEYS
    ): AdminAccount = AdminAccount(
        id = key,
        accountKey = key,
        username = key,
        displayName = displayName,
        phone = phone,
        email = email,
        role = AdminRole.ADMIN.name,
        passwordHash = "hashed_pw_$key",
        passwordSalt = "salt_$key",
        active = active,
        status = status.name,
        permissions = perms,
        linkedUid = linkedUid,
        lockedUntil = lockedUntil,
        deletedAt = deletedAt,
        createdByUsername = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
        createdAt = Timestamp.now()
    )

    private fun buildAdminOnlyState(
        admins: List<AdminAccount>,
        superAdminUid: String = "uid_biswo"
    ) = computeWorkspaceState(
        settings = SharedAuthSettings(
            workspaceName = "Picnic Planner",
            currencySymbol = "₹",
            superAdminUid = superAdminUid
        ),
        plans = emptyList(),
        participants = emptyList(),
        registrations = emptyList(),
        payments = emptyList(),
        expenses = emptyList(),
        admins = admins,
        logs = emptyList()
    )

    @Test
    fun mergeAccountsAndSessions_includesOrphanedSessionsBackfillsLinkedUidAndSortsBiswoFirst() {
        val rawAccounts = listOf(
            biswoAccount(),
            AdminAccount(
                id = "blank_key_admin",
                accountKey = "",
                username = "",
                displayName = "Blank Key Admin",
                email = "BlankKey@Example.com",
                role = AdminRole.SUPER_ADMIN.name, // should be normalized to ADMIN
                passwordHash = "raw_secret_hash",
                passwordSalt = "raw_salt",
                active = true,
                status = AdminAccountStatus.ACTIVE.name,
                linkedUid = "" // should backfill from matching session below
            ),
            sampleOtherAdmin(
                key = "deleted_old",
                status = AdminAccountStatus.INACTIVE,
                active = false,
                deletedAt = Timestamp.now()
            )
        )
        val rawSessions = listOf(
            AdminSession(
                id = "uid_blank",
                uid = "uid_blank",
                accountKey = "blank_key_admin",
                username = "blank_key_admin",
                displayName = "Blank Key Admin",
                email = "blankkey@example.com",
                role = AdminRole.ADMIN.name
            ),
            AdminSession(
                id = "uid_orphan",
                uid = "uid_orphan",
                accountKey = "orphan_maya",
                username = "orphan_maya",
                displayName = "Maya Orphan",
                email = "MAYA@Example.com",
                role = AdminRole.ADMIN.name,
                permissions = AdminPermission.READ_ONLY_KEYS
            )
        )

        val merged = AdminAccountListBuilder.mergeAccountsAndSessions(rawAccounts, rawSessions)

        assertEquals(4, merged.size)
        // biswo.py is always first and stays SUPER_ADMIN
        assertEquals("biswo", merged[0].accountKey)
        assertEquals(AdminRole.SUPER_ADMIN, merged[0].roleEnum)
        assertEquals("HASHED", merged[0].passwordHash)
        assertEquals("SALTED", merged[0].passwordSalt)

        // blank_key_admin recovered from doc.id, demoted to ADMIN, and linkedUid backfilled via session
        val blankKey = merged.firstOrNull { it.accountKey == "blank_key_admin" }
        assertNotNull(blankKey)
        assertEquals("blank_key_admin", blankKey?.username)
        assertEquals(AdminRole.ADMIN.name, blankKey?.role)
        assertEquals("uid_blank", blankKey?.linkedUid)
        assertEquals("HASHED", blankKey?.passwordHash)

        // orphaned session synthesized into a visible AdminAccount
        val orphan = merged.firstOrNull { it.accountKey == "orphan_maya" }
        assertNotNull(orphan)
        assertEquals("maya@example.com", orphan?.email)
        assertEquals("uid_orphan", orphan?.linkedUid)
        assertEquals(AdminAccountStatus.ACTIVE, orphan?.statusEnum)

        // soft-deleted doc preserved in full merge for optional Show Deleted toggle
        val deleted = merged.firstOrNull { it.accountKey == "deleted_old" }
        assertNotNull(deleted)
        assertTrue(deleted?.isSoftDeleted == true)

        // includeSoftDeleted = false strips deleted_old
        val activeOnly = AdminAccountListBuilder.mergeAccountsAndSessions(
            rawAccounts,
            rawSessions,
            includeSoftDeleted = false
        )
        assertNull(activeOnly.firstOrNull { it.accountKey == "deleted_old" })
        assertEquals(3, activeOnly.size)
    }

    @Test
    fun canManageAdmins_allowsBiswoEvenWhenWorkspaceUidIsStaleAndDeniesOthers() {
        val biswoStaleUid = biswoSession(superAdminUid = "uid_biswo_new")
        assertTrue(PicnicFinancialMath.canManageAdmins(biswoStaleUid, "uid_old_stale"))
        assertTrue(PicnicFinancialMath.canManageAdmins(biswoStaleUid, ""))

        val standardAdmin = AdminSession(
            uid = "uid_priya",
            accountKey = "priya",
            username = "priya",
            email = "priya@example.com",
            role = AdminRole.ADMIN.name
        )
        assertFalse(PicnicFinancialMath.canManageAdmins(standardAdmin, "uid_biswo"))

        val nonMasterSuper = AdminSession(
            uid = "uid_fake",
            accountKey = "fake_super",
            username = "fake_super",
            email = "fake@example.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        assertFalse(PicnicFinancialMath.canManageAdmins(nonMasterSuper, "uid_biswo"))
    }

    @Test
    fun biswoSeesSuperAdminAndAllOtherAdmins_includingOrphanedActivePendingInactiveAndSuspended() {
        val merged = AdminAccountListBuilder.mergeAccountsAndSessions(
            accounts = listOf(
                biswoAccount(),
                sampleOtherAdmin("ananya", displayName = "Ananya Active", status = AdminAccountStatus.ACTIVE),
                sampleOtherAdmin("ravi", displayName = "Ravi Pending", status = AdminAccountStatus.PENDING, active = false),
                sampleOtherAdmin("kiran", displayName = "Kiran Inactive", status = AdminAccountStatus.INACTIVE, active = false),
                sampleOtherAdmin("suresh", displayName = "Suresh Suspended", status = AdminAccountStatus.SUSPENDED, active = false)
            ),
            sessions = listOf(
                AdminSession(
                    id = "uid_orphan_dev",
                    uid = "uid_orphan_dev",
                    accountKey = "dev_orphan",
                    username = "dev_orphan",
                    displayName = "Dev Orphan",
                    email = "dev.orphan@example.com",
                    role = AdminRole.ADMIN.name
                )
            )
        )

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = buildAdminOnlyState(merged),
                    currentAdmin = biswoSession(),
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // biswo.py card is shown and protected
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_biswo"))
        composeRule.onNodeWithTag("admin_card_biswo").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_admin_biswo").assertDoesNotExist()
        composeRule.onNodeWithTag("toggle_active_biswo").assertDoesNotExist()
        composeRule.onNodeWithTag("edit_permissions_biswo").assertDoesNotExist()

        // ALL 5 other admins (including orphaned session) are displayed under biswo.py
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admins_under_biswo_header"))
        composeRule.onNodeWithText("Admins Under biswo.py (5)").assertIsDisplayed()

        listOf("ananya", "dev_orphan", "kiran", "ravi", "suresh").forEach { key ->
            composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_$key"))
            composeRule.onNodeWithTag("admin_card_$key").assertIsDisplayed()
        }
    }

    @Test
    fun biswoPerformsFullCrudOnOtherAdmins_createReadUpdatePermissionsPasswordToggleAndSoftDelete() {
        var admins by mutableStateOf(
            listOf(
                biswoAccount(),
                sampleOtherAdmin(
                    key = "priya",
                    displayName = "Priya Coordinator",
                    email = "priya@example.com",
                    phone = "9876500111",
                    status = AdminAccountStatus.ACTIVE,
                    lockedUntil = Timestamp(Date(System.currentTimeMillis() + 300_000L))
                ),
                sampleOtherAdmin(
                    key = "pending_ravi",
                    displayName = "Ravi Applicant",
                    email = "ravi@example.com",
                    status = AdminAccountStatus.PENDING,
                    active = false,
                    perms = AdminPermission.READ_ONLY_KEYS
                )
            )
        )

        var lastCreatedKey: String? = null
        var lastConfiguredPhone: String? = null
        var lastResetPass: Pair<String, String>? = null
        var lastTempPassKey: String? = null
        var lastPermsUpdated: List<String> = emptyList()
        var unlockedKey: String? = null
        var lastSoftDeletedKey: String? = null

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = buildAdminOnlyState(admins),
                    currentAdmin = biswoSession(),
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onCreateAdminWithDetails = { user, display, email, _, pass, phone, perms ->
                        val key = PicnicFinancialMath.normalizeAccountKey(user)
                        lastCreatedKey = key
                        val hashed = PasswordHasher.hashSecret(pass)
                        admins = admins + AdminAccount(
                            id = key,
                            accountKey = key,
                            username = user.trim(),
                            displayName = display.trim(),
                            phone = phone.trim(),
                            email = email.trim().lowercase(),
                            role = AdminRole.ADMIN.name,
                            passwordHash = hashed.hash,
                            passwordSalt = hashed.salt,
                            active = true,
                            status = AdminAccountStatus.ACTIVE.name,
                            permissions = perms,
                            createdByUsername = "biswo.py",
                            createdAt = Timestamp.now()
                        )
                    },
                    onConfigureAdminWithPhone = { target, display, email, _, phone ->
                        lastConfiguredPhone = phone
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) {
                                it.copy(displayName = display.trim(), email = email.trim().lowercase(), phone = phone.trim())
                            } else it
                        }
                    },
                    onToggleActive = { target, active ->
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) {
                                it.copy(
                                    active = active,
                                    status = if (active) AdminAccountStatus.ACTIVE.name else AdminAccountStatus.INACTIVE.name
                                )
                            } else it
                        }
                    },
                    onSetLifecycleStatus = { target, status ->
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) {
                                it.copy(active = status == AdminAccountStatus.ACTIVE, status = status.name)
                            } else it
                        }
                    },
                    onApprovePending = { target ->
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) {
                                it.copy(active = true, status = AdminAccountStatus.ACTIVE.name)
                            } else it
                        }
                    },
                    onRejectPending = { target ->
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) {
                                it.copy(active = false, status = AdminAccountStatus.REJECTED.name)
                            } else it
                        }
                    },
                    onResetPassword = { target, newPass, superPass ->
                        lastResetPass = newPass to superPass
                        assertEquals("biswo1234", superPass)
                        assertNotNull(target.accountKey)
                    },
                    onGenerateTempPassword = { target, superPass ->
                        assertEquals("biswo1234", superPass)
                        lastTempPassKey = target.accountKey
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) it.copy(mustChangePassword = true) else it
                        }
                    },
                    onUpdatePermissions = { target, perms, superPass ->
                        assertEquals("biswo1234", superPass)
                        lastPermsUpdated = perms
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) it.copy(permissions = perms) else it
                        }
                    },
                    onUnlockAccount = { target ->
                        unlockedKey = target.accountKey
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) it.copy(lockedUntil = null, failedAttempts = 0) else it
                        }
                    },
                    onSoftDeleteAdmin = { target, superPass ->
                        assertEquals("biswo1234", superPass)
                        lastSoftDeletedKey = target.accountKey
                        admins = admins.map {
                            if (it.accountKey == target.accountKey) {
                                it.copy(
                                    active = false,
                                    status = AdminAccountStatus.INACTIVE.name,
                                    deletedAt = Timestamp.now(),
                                    deletedBy = "biswo.py"
                                )
                            } else it
                        }
                    },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // CREATE: biswo.py creates new admin "amit_ops"
        composeRule.onNodeWithTag("create_admin_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_admin_username").performScrollTo().performTextInput("amit_ops")
        composeRule.onNodeWithTag("new_admin_display_name").performScrollTo().performTextInput("Amit Ops")
        composeRule.onNodeWithTag("new_admin_phone").performScrollTo().performTextInput("9000011223")
        composeRule.onNodeWithTag("new_admin_email").performScrollTo().performTextInput("amit.ops@example.com")
        composeRule.onNodeWithTag("new_admin_password").performScrollTo().performTextInput("AmitPass#26")
        composeRule.onNodeWithTag("confirm_create_admin").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("amit_ops", lastCreatedKey)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admins_under_biswo_header"))
        composeRule.onNodeWithText("Admins Under biswo.py (3)").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_amit_ops"))
        composeRule.onNodeWithTag("admin_card_amit_ops").assertIsDisplayed()

        // UPDATE (Configure profile + phone + email)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("configure_admin_amit_ops"))
        composeRule.onNodeWithTag("configure_admin_amit_ops").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_admin_display_name").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("edit_admin_display_name").performTextInput("Amit Lead")
        composeRule.onNodeWithTag("edit_admin_phone").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("edit_admin_phone").performTextInput("9111222333")
        composeRule.onNodeWithTag("confirm_configure_admin").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("9111222333", lastConfiguredPhone)
        composeRule.onNodeWithText("Amit Lead").assertIsDisplayed()

        // UPDATE (Approve pending_ravi)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("approve_admin_pending_ravi"))
        composeRule.onNodeWithTag("approve_admin_pending_ravi").performClick()
        composeRule.waitForIdle()
        assertEquals(AdminAccountStatus.ACTIVE, admins.first { it.accountKey == "pending_ravi" }.statusEnum)

        // UPDATE (Unlock locked priya & Suspend & Toggle)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("unlock_admin_priya"))
        composeRule.onNodeWithTag("unlock_admin_priya").performClick()
        composeRule.waitForIdle()
        assertEquals("priya", unlockedKey)

        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("suspend_admin_priya"))
        composeRule.onNodeWithTag("suspend_admin_priya").performClick()
        composeRule.waitForIdle()
        assertEquals(AdminAccountStatus.SUSPENDED, admins.first { it.accountKey == "priya" }.statusEnum)

        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("toggle_active_priya"))
        composeRule.onNodeWithTag("toggle_active_priya").performClick()
        composeRule.waitForIdle()
        assertTrue(admins.first { it.accountKey == "priya" }.active)

        // UPDATE (Permissions with biswo.py password)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("edit_permissions_amit_ops"))
        composeRule.onNodeWithTag("edit_permissions_amit_ops").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("perm_checkbox_manage_expenses").performScrollTo().performClick()
        composeRule.onNodeWithTag("super_admin_confirm_password_input").performScrollTo().performTextInput("biswo1234")
        composeRule.onNodeWithTag("confirm_save_permissions_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertFalse("manage_expenses" in lastPermsUpdated)

        // UPDATE (Reset password with biswo.py password)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("reset_password_amit_ops"))
        composeRule.onNodeWithTag("reset_password_amit_ops").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reset_admin_new_password").performScrollTo().performTextInput("NewStrong9")
        composeRule.onNodeWithTag("reset_admin_confirm_password").performScrollTo().performTextInput("NewStrong9")
        composeRule.onNodeWithTag("super_admin_confirm_password_input").performScrollTo().performTextInput("biswo1234")
        composeRule.onNodeWithTag("confirm_reset_password_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("NewStrong9" to "biswo1234", lastResetPass)

        // UPDATE (Generate temporary password)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("temp_password_amit_ops"))
        composeRule.onNodeWithTag("temp_password_amit_ops").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("super_admin_confirm_password_input").performTextInput("biswo1234")
        composeRule.onNodeWithTag("confirm_generate_temp_password_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("amit_ops", lastTempPassKey)

        // DELETE (Soft-delete amit_ops with biswo.py password)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("delete_admin_amit_ops"))
        composeRule.onNodeWithTag("delete_admin_amit_ops").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("super_admin_confirm_password_input").performTextInput("biswo1234")
        composeRule.onNodeWithTag("confirm_dialog_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("amit_ops", lastSoftDeletedKey)

        // Active count drops back to 2, and "Deleted (1)" toggle reveals soft-deleted amit_ops
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admins_under_biswo_header"))
        composeRule.onNodeWithText("Admins Under biswo.py (2)").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("filter_show_deleted"))
        composeRule.onNodeWithTag("filter_show_deleted").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_amit_ops"))
        composeRule.onNodeWithTag("admin_card_amit_ops").assertIsDisplayed()
        composeRule.onNodeWithText("Deleted").assertIsDisplayed()
    }

    @Test
    fun adminEmptyFilterState_supportsClearFiltersAndPaginationAcrossOtherAdmins() {
        val others = (1..8).map { idx -> sampleOtherAdmin(key = "staff_$idx", displayName = "Staff $idx") }
        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = buildAdminOnlyState(listOf(biswoAccount()) + others),
                    currentAdmin = biswoSession(),
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Page 1 shows 6 of 8 accounts; Next shows page 2
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_page_indicator"))
        composeRule.onNodeWithText("Page 1 of 2 (8 accounts)").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_page_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Page 2 of 2 (8 accounts)").assertIsDisplayed()

        // Unmatched search shows empty state with Clear Filters button
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_search_input"))
        composeRule.onNodeWithTag("admin_search_input").performTextInput("zzz_no_match")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("clear_admin_filters_button"))
        composeRule.onNodeWithTag("clear_admin_filters_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_page_indicator"))
        composeRule.onNodeWithText("Page 1 of 2 (8 accounts)").assertIsDisplayed()
    }

    @Test
    fun regularAdmin_sees403BannerAndCannotListOrCrudOtherAdmins() {
        val state = buildAdminOnlyState(
            listOf(biswoAccount(), sampleOtherAdmin("other_admin", displayName = "Other Admin"))
        )
        val regularSession = AdminSession(
            id = "uid_reg",
            uid = "uid_reg",
            accountKey = "regular_user",
            username = "regular_user",
            displayName = "Regular User",
            email = "regular@example.com",
            role = AdminRole.ADMIN.name,
            permissions = AdminPermission.DEFAULT_STANDARD_KEYS
        )

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = state,
                    currentAdmin = regularSession,
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_dashboard_403_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("create_admin_button").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_card_other_admin").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_card_biswo").assertDoesNotExist()
    }

    @Test
    fun defensiveLegacyMapParsers_recoverNonSuperAdminsWithNumericTimestampsStringPermissionsAndBlankKeys() {
        val rawLegacyAdminMap: Map<String, Any?> = mapOf(
            "username" to "legacy_coordinator",
            "displayName" to "",
            "email" to "  Legacy.Admin@Example.COM  ",
            "role" to "ADMIN",
            "active" to 1,
            "permissions" to "view_plans, manage_plans, view_payments",
            "failedAttempts" to "2",
            "sessionVersion" to 3,
            "lastLoginAt" to 1765843200000L, // millis Long instead of Firestore Timestamp
            "createdAt" to 1765000000L       // seconds Long
        )
        val parsedAccount = AdminAccountListBuilder.parseAdminAccountFromMap("legacy_doc_id", rawLegacyAdminMap)
        assertEquals("legacy_doc_id", parsedAccount.accountKey)
        assertEquals("legacy_coordinator", parsedAccount.username)
        assertEquals("legacy_coordinator", parsedAccount.displayName)
        assertEquals("legacy.admin@example.com", parsedAccount.email)
        assertTrue(parsedAccount.active)
        assertEquals(2, parsedAccount.failedAttempts)
        assertEquals(3L, parsedAccount.sessionVersion)
        assertEquals(listOf("view_plans", "manage_plans", "view_payments"), parsedAccount.permissions)
        assertNotNull(parsedAccount.lastLoginAt)
        assertNotNull(parsedAccount.createdAt)

        val rawLegacySessionMap: Map<String, Any?> = mapOf(
            "username" to "legacy.session",
            "email" to "Session.User@Example.com",
            "permissions" to mapOf("view_plans" to true, "manage_expenses" to false, "manage_people" to "true"),
            "mustChangePassword" to "true",
            "createdAt" to mapOf("seconds" to 1765000000L, "nanoseconds" to 0)
        )
        val parsedSession = AdminAccountListBuilder.parseAdminSessionFromMap("uid_legacy_1", rawLegacySessionMap)
        assertEquals("uid_legacy_1", parsedSession.uid)
        assertEquals("legacy_session", parsedSession.accountKey)
        assertEquals("session.user@example.com", parsedSession.email)
        assertTrue(parsedSession.mustChangePassword)
        assertEquals(listOf("view_plans", "manage_people"), parsedSession.permissions)
        assertNotNull(parsedSession.createdAt)

        // Backfill helper fills missing accountKey, createdByUsername, and normalizes mixed-case email
        val backfill = AdminGovernanceMigration.computeAdditiveAccountBackfill(
            docData = mapOf("email" to "  Admin.Mixed@Example.com ", "active" to true),
            isMasterSuperAdmin = false,
            docId = "admin_mixed"
        )
        assertEquals("admin_mixed", backfill["accountKey"])
        assertEquals("admin.mixed@example.com", backfill["email"])
        assertEquals("biswo.py", backfill["createdByUsername"])
    }

    @Test
    fun darkTulipTheme_rendersBiswoLastLoginAndOtherAdminsWithReadableHierarchy() {
        val merged = AdminAccountListBuilder.mergeAccountsAndSessions(
            accounts = listOf(
                biswoAccount().copy(
                    id = "biswo_py",
                    accountKey = "biswo_py",
                    lastLoginAt = Timestamp(Date(1765843200000L))
                ),
                sampleOtherAdmin("subham", displayName = "Subham Organizer", email = "subham@example.com"),
                sampleOtherAdmin("anita_wait", displayName = "Anita Pending", status = AdminAccountStatus.PENDING, active = false)
            ),
            sessions = emptyList()
        )
        composeRule.setContent {
            PicnicPlannerTheme(appTheme = AppTheme.TULIP, darkTheme = true) {
                AdminManagementScreen(
                    data = buildAdminOnlyState(merged),
                    currentAdmin = biswoSession(),
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_biswo_py"))
        composeRule.onNodeWithTag("admin_card_biswo_py").assertIsDisplayed()
        composeRule.onNodeWithText("Last Login: Never").assertDoesNotExist()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admins_under_biswo_header"))
        composeRule.onNodeWithText("Admins Under biswo.py (2)").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_subham"))
        composeRule.onNodeWithTag("admin_card_subham").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_anita_wait"))
        composeRule.onNodeWithTag("admin_card_anita_wait").assertIsDisplayed()
    }

    @Test
    fun biswoEditsUsernameEmailViewsDetailsValidatesDuplicatesAndSeesCountersAndBanners() {
        var admins by mutableStateOf(
            listOf(
                biswoAccount(),
                sampleOtherAdmin(
                    key = "maya_coord",
                    displayName = "Maya Coordinator",
                    email = "maya@example.com",
                    status = AdminAccountStatus.ACTIVE
                ),
                sampleOtherAdmin(
                    key = "rohan_idle",
                    displayName = "Rohan Inactive",
                    email = "rohan@example.com",
                    status = AdminAccountStatus.INACTIVE,
                    active = false
                ),
                sampleOtherAdmin(
                    key = "sita_wait",
                    displayName = "Sita Pending",
                    email = "sita@example.com",
                    status = AdminAccountStatus.PENDING,
                    active = false
                )
            )
        )
        var refreshTapped = false

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = buildAdminOnlyState(admins),
                    currentAdmin = biswoSession(),
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onConfigureAdminFull = { target, newUser, display, email, _, phone ->
                        val newKey = PicnicFinancialMath.normalizeAccountKey(newUser)
                        admins = admins.map { acct ->
                            if (acct.accountKey == target.accountKey) {
                                acct.copy(
                                    id = newKey,
                                    accountKey = newKey,
                                    username = newUser,
                                    displayName = display.trim(),
                                    email = email.trim().lowercase(),
                                    phone = phone.trim()
                                )
                            } else acct
                        }
                    },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> },
                    isLoading = true,
                    feedbackMessage = "Admin saved cleanly",
                    onRefresh = { refreshTapped = true }
                )
            }
        }
        composeRule.waitForIdle()

        // Loading indicator & feedback banner & Total(4)/Active(2)/Inactive(1)/Pending(1) counters
        composeRule.onNodeWithTag("admin_loading_indicator").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_success_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Admin saved cleanly").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_total_admins").assertIsDisplayed()
        composeRule.onNodeWithText("Total Admins").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_inactive_admins").assertIsDisplayed()
        composeRule.onNodeWithText("Inactive").assertIsDisplayed()

        // Refresh button invokes refresh callback
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("refresh_admins_button"))
        composeRule.onNodeWithTag("refresh_admins_button").performClick()
        assertTrue(refreshTapped)

        // Duplicate username and email prevention in CreateAdminDialog
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("create_admin_button"))
        composeRule.onNodeWithTag("create_admin_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_admin_username").performScrollTo().performTextInput("maya_coord")
        composeRule.onNodeWithTag("new_admin_display_name").performScrollTo().performTextInput("Dup User")
        composeRule.onNodeWithTag("new_admin_email").performScrollTo().performTextInput("MAYA@EXAMPLE.COM")
        composeRule.onNodeWithTag("new_admin_password").performScrollTo().performTextInput("StrongPass1")
        composeRule.onNodeWithText("Username 'maya_coord' is already taken").assertExists()
        composeRule.onNodeWithText("Email 'maya@example.com' is already bound to another admin").assertExists()
        composeRule.onNodeWithTag("confirm_create_admin").assertIsNotEnabled()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()

        // View Individual Details -> Edit -> change username & email
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("view_details_maya_coord"))
        composeRule.onNodeWithTag("view_details_maya_coord").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_details_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("details_edit_admin_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("edit_admin_username").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("edit_admin_username").performTextInput("maya_lead")
        composeRule.onNodeWithTag("edit_admin_email").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("edit_admin_email").performTextInput("maya.lead@example.com")
        composeRule.onNodeWithTag("confirm_configure_admin").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_maya_lead"))
        composeRule.onNodeWithTag("admin_card_maya_lead").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_card_maya_coord").assertDoesNotExist()
    }
}
