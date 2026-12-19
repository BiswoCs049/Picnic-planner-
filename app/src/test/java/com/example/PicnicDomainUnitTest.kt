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
    fun `applyNewPayment supports partial full and prevents invalid or unauthorized overpayment`() {
        val partial = PicnicFinancialMath.applyNewPayment(
            payable = 100.0,
            currentPaid = 0.0,
            paymentAmount = 40.0,
            overpaymentAuthorized = false
        )
        assertEquals(40.0, partial.amountPaid, 0.001)
        assertEquals(60.0, partial.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, partial.paymentStatus)

        val full = PicnicFinancialMath.applyNewPayment(
            payable = 100.0,
            currentPaid = 40.0,
            paymentAmount = 60.0,
            overpaymentAuthorized = false
        )
        assertEquals(100.0, full.amountPaid, 0.001)
        assertEquals(0.0, full.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PAID, full.paymentStatus)

        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyNewPayment(100.0, 40.0, -5.0, false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyNewPayment(100.0, 40.0, 0.0, false)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyNewPayment(100.0, 40.0, 75.0, false)
        }

        val authorizedOver = PicnicFinancialMath.applyNewPayment(
            payable = 100.0,
            currentPaid = 40.0,
            paymentAmount = 75.0,
            overpaymentAuthorized = true
        )
        assertEquals(115.0, authorizedOver.amountPaid, 0.001)
        assertEquals(0.0, authorizedOver.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PAID, authorizedOver.paymentStatus)
    }

    @Test
    fun `applyEditedPayment and applyDeletedPayment recalculate registration balances accurately`() {
        val editedDown = PicnicFinancialMath.applyEditedPayment(
            payable = 100.0,
            currentPaid = 100.0,
            oldAmount = 60.0,
            newAmount = 30.0,
            overpaymentAuthorized = false
        )
        assertEquals(70.0, editedDown.amountPaid, 0.001)
        assertEquals(30.0, editedDown.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, editedDown.paymentStatus)

        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.applyEditedPayment(100.0, 70.0, 30.0, 80.0, false)
        }

        val deletedOne = PicnicFinancialMath.applyDeletedPayment(
            payable = 100.0,
            currentPaid = 70.0,
            deletedAmount = 40.0
        )
        assertEquals(30.0, deletedOne.amountPaid, 0.001)
        assertEquals(70.0, deletedOne.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, deletedOne.paymentStatus)

        val deletedAll = PicnicFinancialMath.applyDeletedPayment(
            payable = 100.0,
            currentPaid = 30.0,
            deletedAmount = 30.0
        )
        assertEquals(0.0, deletedAll.amountPaid, 0.001)
        assertEquals(100.0, deletedAll.remainingBalance, 0.001)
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
            amountPayable = 100.0,
            amountPaid = 25.0,
            remainingBalance = 75.0,
            paymentStatus = PaymentStatus.PARTIAL.name,
            attendanceStatus = AttendanceStatus.CONFIRMED.name,
            active = true
        )
        val settledViaSlider = 50.0
        val recalculated = PicnicFinancialMath.applyNewPayment(
            payable = regBefore.amountPayable,
            currentPaid = regBefore.amountPaid,
            paymentAmount = settledViaSlider,
            overpaymentAuthorized = false
        )
        assertEquals(75.0, recalculated.amountPaid, 0.001)
        assertEquals(25.0, recalculated.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, recalculated.paymentStatus)

        val regAfter = regBefore.copy(
            amountPaid = recalculated.amountPaid,
            remainingBalance = recalculated.remainingBalance,
            paymentStatus = recalculated.paymentStatus.name
        )
        val paymentsAfter = listOf(
            Payment(id = "pay_init", picnicPlanId = "plan1", participantId = "p2", amount = 25.0, voided = false),
            Payment(id = "pay_slider", picnicPlanId = "plan1", participantId = "p2", amount = settledViaSlider, voided = false)
        )
        val expenses = listOf(
            Expense(id = "exp1", picnicPlanId = "plan1", category = ExpenseCategory.FOOD_AND_GROCERIES.name, amount = 30.0)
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
        assertEquals(75.0, stateAfter.dashboard.totalCollected, 0.001)
        assertEquals(25.0, stateAfter.dashboard.totalPending, 0.001)
        assertEquals(30.0, stateAfter.dashboard.totalExpenses, 0.001)
        assertEquals(45.0, stateAfter.dashboard.remainingBalance, 0.001)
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
}


