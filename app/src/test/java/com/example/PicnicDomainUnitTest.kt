package com.example

import com.example.data.model.AdminAccount
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.Participant
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.example.data.model.SharedAuthSettings
import com.example.data.security.PasswordHasher
import com.example.ui.viewmodel.computeWorkspaceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PicnicDomainUnitTest {

    @Test
    fun `enum parsers handle known values and safe fallbacks`() {
        assertEquals(AdminRole.SUPER_ADMIN, AdminRole.fromRaw("SUPER_ADMIN"))
        assertEquals(AdminRole.ADMIN, AdminRole.fromRaw("UNKNOWN"))

        assertEquals(PicnicStatus.COMPLETED, PicnicStatus.fromRaw("COMPLETED"))
        assertEquals(PicnicStatus.DRAFT, PicnicStatus.fromRaw(null))

        assertEquals(PaymentStatus.PARTIAL, PaymentStatus.fromRaw("PARTIAL"))
        assertEquals(PaymentStatus.PENDING, PaymentStatus.fromRaw("OTHER"))

        assertEquals(PaymentMethod.BANK_TRANSFER, PaymentMethod.fromRaw("BANK_TRANSFER"))
        assertEquals(PaymentMethod.CASH, PaymentMethod.fromRaw("BAD"))

        assertEquals(ExpenseCategory.TICKETS_AND_FEES, ExpenseCategory.fromRaw("TICKETS_AND_FEES"))
        assertEquals(ExpenseCategory.MISCELLANEOUS, ExpenseCategory.fromRaw("NONE"))
    }

    @Test
    fun `admin session role check identifies super admin`() {
        val superAdmin = AdminSession(role = AdminRole.SUPER_ADMIN.name)
        val regularAdmin = AdminSession(role = AdminRole.ADMIN.name)
        assertTrue(superAdmin.isSuperAdmin)
        assertFalse(regularAdmin.isSuperAdmin)
    }

    @Test
    fun `normalizeAccountKey sanitizes spaces casing and symbols`() {
        assertEquals("meadow_admin_1", PicnicFinancialMath.normalizeAccountKey("  Meadow.Admin 1 "))
        assertEquals("super-admin_02", PicnicFinancialMath.normalizeAccountKey("Super-Admin_02"))
    }

    @Test
    fun `computePaymentStatus handles paid partial and pending boundaries`() {
        assertEquals(PaymentStatus.PAID, PicnicFinancialMath.computePaymentStatus(60.0, 60.0))
        assertEquals(PaymentStatus.PAID, PicnicFinancialMath.computePaymentStatus(60.0, 59.996))
        assertEquals(PaymentStatus.PARTIAL, PicnicFinancialMath.computePaymentStatus(60.0, 59.99))
        assertEquals(PaymentStatus.PARTIAL, PicnicFinancialMath.computePaymentStatus(60.0, 25.0))
        assertEquals(PaymentStatus.PENDING, PicnicFinancialMath.computePaymentStatus(60.0, 0.0))
    }

    @Test
    fun `applyNewPayment enforces min 300 default 500 and allows any higher amount`() {
        assertEquals(500.0, PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT, 0.001)
        assertEquals(300.0, PicnicFinancialMath.MIN_PAYMENT_AMOUNT, 0.001)
        assertEquals(500.0, PicnicPlan().perPersonContribution, 0.001)

        val partial = PicnicFinancialMath.applyNewPayment(
            payable = 500.0,
            currentPaid = 0.0,
            paymentAmount = 300.0,
            overpaymentAuthorized = false
        )
        assertEquals(300.0, partial.amountPaid, 0.001)
        assertEquals(200.0, partial.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, partial.paymentStatus)

        val fullDefault = PicnicFinancialMath.applyNewPayment(
            payable = 500.0,
            currentPaid = 0.0,
            paymentAmount = 500.0,
            overpaymentAuthorized = false
        )
        assertEquals(500.0, fullDefault.amountPaid, 0.001)
        assertEquals(0.0, fullDefault.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PAID, fullDefault.paymentStatus)

        // Strict minimum < 300 rejected
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyNewPayment(500.0, 0.0, -5.0, false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyNewPayment(500.0, 0.0, 0.0, false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyNewPayment(500.0, 0.0, 299.99, true)
        }

        // Any amount >= 300 allowed even without explicit overpayment flag
        val higherAmount = PicnicFinancialMath.applyNewPayment(
            payable = 500.0,
            currentPaid = 300.0,
            paymentAmount = 1200.0,
            overpaymentAuthorized = false
        )
        assertEquals(1500.0, higherAmount.amountPaid, 0.001)
        assertEquals(0.0, higherAmount.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PAID, higherAmount.paymentStatus)
    }

    @Test
    fun `applyEditedPayment and applyDeletedPayment recalculate registration balances accurately`() {
        val editedDown = PicnicFinancialMath.applyEditedPayment(
            payable = 1000.0,
            currentPaid = 1000.0,
            oldAmount = 600.0,
            newAmount = 300.0,
            overpaymentAuthorized = false
        )
        assertEquals(700.0, editedDown.amountPaid, 0.001)
        assertEquals(300.0, editedDown.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, editedDown.paymentStatus)

        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyEditedPayment(1000.0, 700.0, 300.0, 250.0, false)
        }

        val editedAbove = PicnicFinancialMath.applyEditedPayment(
            payable = 500.0,
            currentPaid = 500.0,
            oldAmount = 500.0,
            newAmount = 850.0,
            overpaymentAuthorized = false
        )
        assertEquals(850.0, editedAbove.amountPaid, 0.001)
        assertEquals(0.0, editedAbove.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PAID, editedAbove.paymentStatus)

        val deletedOne = PicnicFinancialMath.applyDeletedPayment(
            payable = 500.0,
            currentPaid = 500.0,
            deletedAmount = 300.0
        )
        assertEquals(200.0, deletedOne.amountPaid, 0.001)
        assertEquals(300.0, deletedOne.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, deletedOne.paymentStatus)

        val deletedAll = PicnicFinancialMath.applyDeletedPayment(
            payable = 500.0,
            currentPaid = 300.0,
            deletedAmount = 300.0
        )
        assertEquals(0.0, deletedAll.amountPaid, 0.001)
        assertEquals(500.0, deletedAll.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PENDING, deletedAll.paymentStatus)
    }

    @Test
    fun `computeWorkspaceState calculates all dashboard KPIs plan summaries and participant statuses`() {
        val plans = listOf(
            PicnicPlan(id = "plan1", name = "Lake Picnic", destination = "Emerald Lake", picnicDate = "2026-12-28", status = PicnicStatus.UPCOMING.name),
            PicnicPlan(id = "plan2", name = "Hill Hike", destination = "Pine Ridge", picnicDate = "2026-11-10", status = PicnicStatus.COMPLETED.name)
        )
        val participants = listOf(
            Participant(id = "p1", fullName = "Clara", registrationDate = "2026-12-01"),
            Participant(id = "p2", fullName = "Marcus", registrationDate = "2026-12-02"),
            Participant(id = "p3", fullName = "Priya", registrationDate = "2026-12-03")
        )
        val registrations = listOf(
            PicnicParticipant(id = "r1", picnicPlanId = "plan1", participantId = "p1", amountPayable = 60.0, amountPaid = 60.0, remainingBalance = 0.0, paymentStatus = PaymentStatus.PAID.name, active = true),
            PicnicParticipant(id = "r2", picnicPlanId = "plan1", participantId = "p2", amountPayable = 60.0, amountPaid = 25.0, remainingBalance = 35.0, paymentStatus = PaymentStatus.PARTIAL.name, active = true),
            PicnicParticipant(id = "r3", picnicPlanId = "plan2", participantId = "p3", amountPayable = 40.0, amountPaid = 0.0, remainingBalance = 40.0, paymentStatus = PaymentStatus.PENDING.name, active = true),
            PicnicParticipant(id = "r_inactive", picnicPlanId = "plan1", participantId = "p3", amountPayable = 999.0, amountPaid = 0.0, remainingBalance = 999.0, active = false)
        )
        val payments = listOf(
            Payment(id = "pay1", picnicPlanId = "plan1", participantId = "p1", amount = 60.0, voided = false),
            Payment(id = "pay2", picnicPlanId = "plan1", participantId = "p2", amount = 25.0, voided = false),
            Payment(id = "pay_void", picnicPlanId = "plan1", participantId = "p2", amount = 500.0, voided = true)
        )
        val expenses = listOf(
            Expense(id = "e1", picnicPlanId = "plan1", category = ExpenseCategory.TRANSPORTATION.name, amount = 30.0),
            Expense(id = "e2", picnicPlanId = "plan2", category = ExpenseCategory.FOOD_AND_GROCERIES.name, amount = 20.0)
        )
        val admins = listOf(
            AdminAccount(accountKey = "super", username = "super", active = true),
            AdminAccount(accountKey = "helper", username = "helper", active = true),
            AdminAccount(accountKey = "disabled", username = "disabled", active = false)
        )

        val state = computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Meadow Club", currencySymbol = "$"),
            plans = plans,
            participants = participants,
            registrations = registrations,
            payments = payments,
            expenses = expenses,
            admins = admins,
            logs = emptyList()
        )

        val dash = state.dashboard
        assertEquals(3, dash.totalParticipants)
        assertEquals(160.0, dash.totalPayable, 0.001)
        assertEquals(85.0, dash.totalCollected, 0.001)
        assertEquals(75.0, dash.totalPending, 0.001)
        assertEquals(50.0, dash.totalExpenses, 0.001)
        assertEquals(35.0, dash.remainingBalance, 0.001)
        assertEquals(2, dash.totalPlans)
        assertEquals(2, dash.totalAdmins)
        assertEquals(1, dash.paidCount)
        assertEquals(1, dash.partialCount)
        assertEquals(1, dash.pendingCount)
        assertEquals(30.0, dash.expenseByCategory[ExpenseCategory.TRANSPORTATION] ?: 0.0, 0.001)
        assertEquals(20.0, dash.expenseByCategory[ExpenseCategory.FOOD_AND_GROCERIES] ?: 0.0, 0.001)
        assertEquals(1, dash.upcomingPlans.size)
        assertEquals("plan1", dash.upcomingPlans.first().plan.id)
        assertEquals(2, dash.recentPayments.size)

        val plan1Summary = state.planSummaries.first { it.plan.id == "plan1" }
        assertEquals(120.0, plan1Summary.totalPayable, 0.001)
        assertEquals(85.0, plan1Summary.totalCollected, 0.001)
        assertEquals(35.0, plan1Summary.totalPending, 0.001)
        assertEquals(30.0, plan1Summary.totalExpenses, 0.001)
        assertEquals(55.0, plan1Summary.remainingFund, 0.001)
    }

    @Test
    fun `only main super user biswo can manage users and super admins`() {
        val biswo = AdminSession(
            uid = "uid_biswo",
            accountKey = "biswo",
            username = "biswo",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        val secondarySuper = AdminSession(
            uid = "uid_secondary_super",
            accountKey = "co_super",
            username = "co_super",
            email = "cosuper@example.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        val downloaderAdmin = AdminSession(
            uid = "uid_downloader",
            accountKey = "downloader_1",
            username = "downloader_1",
            email = "downloader@example.com",
            role = AdminRole.ADMIN.name
        )

        assertTrue(biswo.isMainSuperAdmin)
        assertTrue(PicnicFinancialMath.canManageAdmins(biswo, "uid_biswo"))
        assertTrue(PicnicFinancialMath.canManageAdmins(biswo, "pending_biswo"))

        assertFalse(secondarySuper.isMainSuperAdmin)
        assertFalse(PicnicFinancialMath.canManageAdmins(secondarySuper, "uid_biswo"))
        assertFalse(PicnicFinancialMath.canManageAdmins(downloaderAdmin, "uid_biswo"))
    }

    @Test
    fun `password hasher verifies biswo1234 password and 123456 auth key`() {
        val passHash = PasswordHasher.hashSecret("biswo1234")
        val keyHash = PasswordHasher.hashSecret("123456")

        assertTrue(PasswordHasher.verifySecret("biswo1234", passHash.hash, passHash.salt))
        assertFalse(PasswordHasher.verifySecret("wrong", passHash.hash, passHash.salt))
        assertTrue(PasswordHasher.verifySecret("123456", keyHash.hash, keyHash.salt))
        assertFalse(PasswordHasher.verifySecret("654321", keyHash.hash, keyHash.salt))
    }

    @Test
    fun `attendance status options and people slider payment settlement update gross collection`() {
        assertEquals(AttendanceStatus.CONFIRMED, AttendanceStatus.fromRaw("CONFIRMED"))
        assertEquals(AttendanceStatus.DENIED, AttendanceStatus.fromRaw("DENIED"))
        assertEquals(AttendanceStatus.MAYBE, AttendanceStatus.fromRaw("MAYBE"))
        assertEquals(AttendanceStatus.CONFIRMED, AttendanceStatus.fromRaw("INVALID"))

        val regBefore = PicnicParticipant(
            id = "r_marcus",
            picnicPlanId = "plan1",
            participantId = "p2",
            participantName = "Marcus",
            amountPayable = 1000.0,
            amountPaid = 300.0,
            remainingBalance = 700.0,
            paymentStatus = PaymentStatus.PARTIAL.name,
            attendanceStatus = AttendanceStatus.CONFIRMED.name,
            active = true
        )
        val settledViaSlider = 500.0
        val recalculated = PicnicFinancialMath.applyNewPayment(
            payable = regBefore.amountPayable,
            currentPaid = regBefore.amountPaid,
            paymentAmount = settledViaSlider,
            overpaymentAuthorized = false
        )
        assertEquals(800.0, recalculated.amountPaid, 0.001)
        assertEquals(200.0, recalculated.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, recalculated.paymentStatus)

        val regAfter = regBefore.copy(
            amountPaid = recalculated.amountPaid,
            remainingBalance = recalculated.remainingBalance,
            paymentStatus = recalculated.paymentStatus.name
        )
        val paymentsAfter = listOf(
            Payment(id = "pay_init", picnicPlanId = "plan1", participantId = "p2", amount = 300.0, voided = false),
            Payment(id = "pay_slider", picnicPlanId = "plan1", participantId = "p2", amount = settledViaSlider, voided = false)
        )
        val expenses = listOf(
            Expense(id = "exp1", picnicPlanId = "plan1", category = ExpenseCategory.FOOD_AND_GROCERIES.name, amount = 250.0)
        )
        val stateAfter = computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Club", currencySymbol = "$"),
            plans = listOf(PicnicPlan(id = "plan1", name = "Lake", destination = "Lake", picnicDate = "2026-08-01")),
            participants = listOf(Participant(id = "p2", fullName = "Marcus", registrationDate = "2026-08-01")),
            registrations = listOf(regAfter),
            payments = paymentsAfter,
            expenses = expenses,
            admins = emptyList(),
            logs = emptyList()
        )
        assertEquals(800.0, stateAfter.dashboard.totalCollected, 0.001)
        assertEquals(200.0, stateAfter.dashboard.totalPending, 0.001)
        assertEquals(250.0, stateAfter.dashboard.totalExpenses, 0.001)
        assertEquals(550.0, stateAfter.dashboard.remainingBalance, 0.001)
    }

    @Test
    fun `sole super admin biswo_py uses valid firestore accountKey and flags legacy AlokKumar`() {
        assertEquals("biswo", PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY)
        assertEquals("biswo.py", PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME)
        assertTrue(Regex("^[a-z0-9_\\-]+$").matches(PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY))

        val biswoSession = AdminSession(
            uid = "uid_biswo",
            accountKey = "biswo",
            username = "biswo1234",
            displayName = "Chief Organizer",
            email = "BiswoPrakash337@Gmail.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        assertTrue(biswoSession.isMainSuperAdmin)
        assertEquals("biswo.py", biswoSession.effectiveUsername)
        assertEquals("biswo.py", biswoSession.effectiveDisplayName)

        val dummyAdminSession = AdminSession(
            uid = "uid_dummy",
            accountKey = "dummy_admin",
            username = "dummy_admin",
            displayName = "Dummy Admin",
            email = "admin.dummy@example.com",
            role = AdminRole.ADMIN.name
        )
        assertFalse(dummyAdminSession.isMainSuperAdmin)
        assertEquals("dummy_admin", dummyAdminSession.effectiveUsername)

        val alokAccount = AdminAccount(
            accountKey = "alokkumar",
            username = "AlokKumar",
            displayName = "Alok Kumar",
            email = "alok.dummy@example.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        assertTrue(
            PicnicFinancialMath.isLegacyExtraSuperAdmin(
                alokAccount.accountKey,
                alokAccount.username,
                alokAccount.email,
                alokAccount.role
            )
        )
        assertEquals(AdminRole.ADMIN, alokAccount.roleEnum)

        assertFalse(
            PicnicFinancialMath.isLegacyExtraSuperAdmin(
                "biswo",
                "biswo.py",
                "biswoprakash337@gmail.com",
                AdminRole.SUPER_ADMIN.name
            )
        )
    }

    @Test
    fun `obsidian violet picture palette tokens preserve strong contrast and exact hues`() {
        assertEquals(androidx.compose.ui.graphics.Color(0xFF0B0714), com.example.ui.theme.DarkForestBg)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF161028), com.example.ui.theme.DarkForestSurface)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF281154), com.example.ui.theme.ForestDeep)
        assertEquals(androidx.compose.ui.graphics.Color(0xFF8B3DFF), com.example.ui.theme.ForestPrimary)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFC08CFF), com.example.ui.theme.SageMedium)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFF7F6FC), com.example.ui.theme.DarkForestText)
        assertEquals(androidx.compose.ui.graphics.Color(0xFFEDE4FF), com.example.ui.theme.SageSoft)
    }

    @Test
    fun `master super admin email vs other device emails correctly decide auto access vs sign-in gate`() {
        assertTrue(PicnicFinancialMath.isMasterSuperAdminEmail("biswoprakash337@gmail.com"))
        assertTrue(PicnicFinancialMath.isMasterSuperAdminEmail("BiswoPrakash337@Gmail.com"))
        assertFalse(PicnicFinancialMath.isMasterSuperAdminEmail("other.device@gmail.com"))
        assertFalse(PicnicFinancialMath.isMasterSuperAdminEmail("admin.dummy@example.com"))

        val gatePrompt = com.example.data.remote.GateAccessResult.SignInRequired(
            suggestedUsername = "rahul",
            infoMessage = "Enter password and shared key"
        )
        assertEquals("rahul", gatePrompt.suggestedUsername)
    }

    @Test
    fun `additive governance migration is idempotent and preserves existing access and financial calculations`() {
        val legacyActiveAdmin = mapOf(
            "username" to "helper_one",
            "role" to "ADMIN",
            "active" to true,
            "passwordHash" to "legacy_hash_kept_intact"
        )
        val backfill1 = com.example.data.remote.AdminGovernanceMigration.computeAdditiveAccountBackfill(
            legacyActiveAdmin,
            isMasterSuperAdmin = false
        )
        assertEquals("ACTIVE", backfill1["status"])
        assertEquals(
            com.example.data.model.AdminPermission.DEFAULT_STANDARD_KEYS,
            backfill1["permissions"]
        )
        assertEquals(false, backfill1["mustChangePassword"])
        assertFalse(backfill1.containsKey("passwordHash"))

        // Second pass on backfilled document produces an empty patch (strictly idempotent)
        val alreadyMigrated = legacyActiveAdmin + backfill1
        val backfill2 = com.example.data.remote.AdminGovernanceMigration.computeAdditiveAccountBackfill(
            alreadyMigrated,
            isMasterSuperAdmin = false
        )
        assertTrue(backfill2.isEmpty())

        val biswoSessionBackfill = com.example.data.remote.AdminGovernanceMigration.computeAdditiveSessionBackfill(
            emptyMap(),
            isMasterSuperAdmin = true
        )
        assertEquals(com.example.data.model.AdminPermission.ALL_KEYS, biswoSessionBackfill["permissions"])
    }

    @Test
    fun `permission model grants master full access and honors restricted normal admin permissions`() {
        val biswo = AdminSession(
            uid = "u_biswo",
            accountKey = "biswo",
            username = "biswo.py",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name,
            permissions = emptyList()
        )
        assertTrue(biswo.hasPermission(com.example.data.model.AdminPermission.MANAGE_PLANS))
        assertTrue(biswo.hasPermission(com.example.data.model.AdminPermission.VIEW_ACTIVITY_LOGS))

        // Legacy session with null permission list defaults safely to standard permissions
        val legacyAdmin = AdminSession(
            uid = "u_legacy",
            accountKey = "legacy",
            username = "legacy",
            role = AdminRole.ADMIN.name,
            permissions = null
        )
        assertTrue(legacyAdmin.hasPermission(com.example.data.model.AdminPermission.VIEW_PAYMENTS))

        // Explicitly restricted read-only admin cannot access manage_* actions
        val readOnlyAdmin = AdminSession(
            uid = "u_ro",
            accountKey = "readonly",
            username = "readonly",
            role = AdminRole.ADMIN.name,
            permissions = com.example.data.model.AdminPermission.READ_ONLY_KEYS
        )
        assertTrue(readOnlyAdmin.hasPermission(com.example.data.model.AdminPermission.VIEW_PLANS))
        assertFalse(readOnlyAdmin.hasPermission(com.example.data.model.AdminPermission.MANAGE_PLANS))
        assertFalse(readOnlyAdmin.hasPermission(com.example.data.model.AdminPermission.MANAGE_PAYMENTS))
    }

    @Test
    fun `soft deleted or deactivated admins do not distort financial totals or created records`() {
        val plan = PicnicPlan(id = "p1", name = "Lake", picnicDate = "2026-12-20")
        val participant = Participant(id = "part1", fullName = "Sam")
        val reg = PicnicParticipant(
            id = "reg1",
            picnicPlanId = "p1",
            participantId = "part1",
            amountPayable = 100.0,
            amountPaid = 60.0,
            remainingBalance = 40.0,
            paymentStatus = PaymentStatus.PARTIAL.name,
            active = true
        )
        val payment = Payment(
            id = "pay1",
            picnicPlanId = "p1",
            participantId = "part1",
            amount = 60.0,
            recordedByUsername = "deleted_admin",
            voided = false
        )
        val expense = Expense(
            id = "exp1",
            picnicPlanId = "p1",
            category = ExpenseCategory.FOOD_AND_GROCERIES.name,
            amount = 25.0,
            addedByUsername = "deleted_admin"
        )
        val softDeletedAdmin = AdminAccount(
            accountKey = "deleted_admin",
            username = "deleted_admin",
            active = false,
            status = com.example.data.model.AdminAccountStatus.INACTIVE.name,
            deletedAt = com.google.firebase.Timestamp.now()
        )
        val activeSuper = AdminAccount(
            accountKey = "biswo",
            username = "biswo.py",
            active = true,
            status = com.example.data.model.AdminAccountStatus.ACTIVE.name
        )

        val state = computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Club", currencySymbol = "$"),
            plans = listOf(plan),
            participants = listOf(participant),
            registrations = listOf(reg),
            payments = listOf(payment),
            expenses = listOf(expense),
            admins = listOf(activeSuper, softDeletedAdmin),
            logs = emptyList()
        )

        assertEquals(1, state.dashboard.totalAdmins)
        assertEquals(100.0, state.dashboard.totalPayable, 0.001)
        assertEquals(60.0, state.dashboard.totalCollected, 0.001)
        assertEquals(40.0, state.dashboard.totalPending, 0.001)
        assertEquals(25.0, state.dashboard.totalExpenses, 0.001)
        assertEquals(35.0, state.dashboard.remainingBalance, 0.001)
    }

    @Test
    fun `invite link helper builds sanitized web, apk, and deep links without secrets`() {
        val sampleHost = "https://biswo-py.github.io/picnic-planner"
        val apkUrl = com.example.util.InviteLinkHelper.buildDirectApkUrl(sampleHost)
        assertEquals(
            "$sampleHost/PicnicPlanner.apk",
            apkUrl
        )
        val pageUrl = com.example.util.InviteLinkHelper.buildDownloadPageUrl(sampleHost)
        assertEquals(
            "$sampleHost/download.html",
            pageUrl
        )
        assertFalse(com.example.util.InviteLinkHelper.isConfiguredHostingUrl(com.example.util.InviteLinkHelper.DEFAULT_GITHUB_PAGES_TEMPLATE))

        val inviteUrl = com.example.util.InviteLinkHelper.buildInviteWebUrl(
            baseUrl = sampleHost,
            workspaceName = "Meadow Picnic Club",
            username = " @rahul_01 ",
            mode = com.example.util.InviteMode.SIGN_IN
        )
        assertTrue(inviteUrl.contains("username=rahul_01"))
        assertTrue(inviteUrl.contains("workspace=Meadow%20Picnic%20Club"))
        assertTrue(inviteUrl.contains("mode=signin"))

        val deepLink = com.example.util.InviteLinkHelper.buildDeepLinkUri(
            workspaceName = "Meadow Picnic Club",
            username = "rahul_01",
            mode = com.example.util.InviteMode.SIGN_IN
        )
        val parsed = com.example.util.InviteLinkHelper.parseInviteUriString(deepLink)
        assertEquals("rahul_01", parsed?.username)
        assertEquals("Meadow Picnic Club", parsed?.workspaceName)
        assertEquals(com.example.util.InviteMode.SIGN_IN, parsed?.mode)

        // Request-access link parses cleanly and non-matching schemes return null
        val reqLink = com.example.util.InviteLinkHelper.buildDeepLinkUri(
            workspaceName = "Meadow Picnic Club",
            mode = com.example.util.InviteMode.REQUEST_ACCESS
        )
        val parsedReq = com.example.util.InviteLinkHelper.parseInviteUriString(reqLink)
        assertEquals(com.example.util.InviteMode.REQUEST_ACCESS, parsedReq?.mode)
        assertEquals(null, com.example.util.InviteLinkHelper.parseInviteUriString("https://example.com/invite"))

        val deepOnlyMsg = com.example.util.InviteLinkHelper.buildInviteShareMessage(
            workspaceName = "Meadow Picnic Club",
            username = "rahul_01"
        )
        assertTrue(deepOnlyMsg.contains("picnicplanner://invite"))
        assertFalse(deepOnlyMsg.contains("ais-pre-"))

        val hostedMsg = com.example.util.InviteLinkHelper.buildInviteShareMessage(
            baseUrl = sampleHost,
            workspaceName = "Meadow Picnic Club",
            username = "rahul_01"
        )
        assertTrue(hostedMsg.contains("PicnicPlanner.apk"))
        assertTrue(hostedMsg.contains("download.html"))
        assertTrue(hostedMsg.contains("picnicplanner://invite"))
        assertFalse(hostedMsg.contains("biswo1234"))
    }

    @Test
    fun `pure kotlin QR code generator produces valid finder pattern matrix for invite deep links`() {
        val matrix = com.example.util.QrCodeGenerator.generate(
            "picnicplanner://invite?username=rahul_01&workspace=Meadow%20Picnic%20Club&mode=signin"
        )
        assertTrue(matrix != null)
        val qr = matrix!!
        assertTrue(qr.size >= 21)
        // Top-left 7x7 finder outer border corners + center must be dark
        assertTrue(qr.modules[0][0])
        assertTrue(qr.modules[0][6])
        assertTrue(qr.modules[6][0])
        assertTrue(qr.modules[3][3])
        // Separator ring at (7, 0..7) must be light
        assertFalse(qr.modules[7][0])
        assertFalse(qr.modules[0][7])
    }
}



