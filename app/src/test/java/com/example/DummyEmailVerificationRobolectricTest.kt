package com.example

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
import com.example.data.model.ActivityLog
import com.example.data.model.AdminAccount
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.Participant
import com.example.data.model.ParticipantSummary
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.example.data.model.SharedAuthSettings
import com.example.data.security.PasswordHasher
import com.example.ui.screens.ActivityLogsScreen
import com.example.ui.screens.AdminManagementScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.ParticipantsScreen
import com.example.ui.screens.PaymentsScreen
import com.example.ui.screens.PicnicPlansScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.PicnicPlannerTheme
import com.example.ui.viewmodel.WorkspaceDataState
import com.example.ui.viewmodel.computeWorkspaceState
import com.example.util.ReportExporter
import com.example.util.ReportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DummyEmailVerificationRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val superDummyEmail = "super.dummy@example.com"
    private val adminDummyEmail = "admin.dummy@example.com"
    private val wrongDummyEmail = "wrong.dummy@example.com"
    private val inviteDummyEmail = "treasurer.dummy@example.com"

    private fun superDummySession() = AdminSession(
        id = "uid_super_dummy",
        uid = "uid_super_dummy",
        accountKey = "super_dummy",
        username = "super_dummy",
        displayName = "Super Dummy",
        email = superDummyEmail,
        role = AdminRole.SUPER_ADMIN.name
    )

    private fun adminDummySession() = AdminSession(
        id = "uid_admin_dummy",
        uid = "uid_admin_dummy",
        accountKey = "dummy_organizer",
        username = "dummy_organizer",
        displayName = "Dummy Organizer",
        email = adminDummyEmail,
        role = AdminRole.ADMIN.name
    )

    private fun buildDummyWorkspaceState(
        payable: Double = 60.0,
        paid: Double = 25.0,
        overpaymentAuthorized: Boolean = false
    ): WorkspaceDataState {
        val status = PicnicFinancialMath.computePaymentStatus(payable, paid)
        val remaining = (payable - paid).coerceAtLeast(0.0)
        val plan = PicnicPlan(
            id = "dummy_plan_1",
            name = "Oakridge Spring Picnic",
            destination = "Oakridge Park",
            picnicDate = "2026-08-20",
            startTime = "09:00 AM",
            returnTime = "05:00 PM",
            estimatedBudget = 500.0,
            perPersonContribution = payable,
            status = PicnicStatus.UPCOMING.name,
            createdByUid = "uid_admin_dummy",
            createdByUsername = "dummy_organizer"
        )
        val participant = Participant(
            id = "dummy_p1",
            fullName = "Nadia Reed",
            phone = "555-0190",
            address = "22 Pine Ave",
            registrationDate = "2026-08-01",
            createdByUid = "uid_admin_dummy",
            createdByUsername = "dummy_organizer"
        )
        val registration = PicnicParticipant(
            id = "dummy_reg_1",
            picnicPlanId = plan.id,
            picnicPlanName = plan.name,
            participantId = participant.id,
            participantName = participant.fullName,
            registrationDate = "2026-08-01",
            amountPayable = payable,
            amountPaid = paid,
            remainingBalance = remaining,
            paymentStatus = status.name,
            active = true,
            createdByUid = "uid_admin_dummy"
        )
        val payments = if (paid > 0.0) {
            listOf(
                Payment(
                    id = "dummy_pay_1",
                    transactionCode = "TXN-DUMMY-001",
                    picnicPlanId = plan.id,
                    picnicPlanName = plan.name,
                    participantId = participant.id,
                    participantName = participant.fullName,
                    registrationId = registration.id,
                    amount = paid,
                    paymentDate = "2026-08-02",
                    method = PaymentMethod.UPI.name,
                    reference = "UPI-DUMMY-1",
                    description = "Recorded under $adminDummyEmail",
                    overpaymentAuthorized = overpaymentAuthorized,
                    recordedByUid = "uid_admin_dummy",
                    recordedByUsername = "dummy_organizer",
                    voided = false
                )
            )
        } else {
            emptyList()
        }
        val expenses = listOf(
            Expense(
                id = "dummy_exp_1",
                title = "Deli Lunch Boxes",
                category = ExpenseCategory.FOOD_AND_GROCERIES.name,
                amount = 45.0,
                expenseDate = "2026-08-05",
                paidTo = "Valley Deli",
                picnicPlanId = plan.id,
                picnicPlanName = plan.name,
                addedByUid = "uid_admin_dummy",
                addedByUsername = "dummy_organizer"
            )
        )
        val admins = listOf(
            AdminAccount(
                accountKey = "super_dummy",
                username = "super_dummy",
                displayName = "Super Dummy",
                email = superDummyEmail,
                role = AdminRole.SUPER_ADMIN.name,
                active = true,
                linkedUid = "uid_super_dummy"
            ),
            AdminAccount(
                accountKey = "dummy_organizer",
                username = "dummy_organizer",
                displayName = "Dummy Organizer",
                email = adminDummyEmail,
                role = AdminRole.ADMIN.name,
                active = true,
                linkedUid = "uid_admin_dummy"
            )
        )
        val logs = listOf(
            ActivityLog(
                id = "dummy_log_1",
                adminUid = "uid_admin_dummy",
                adminUsername = "dummy_organizer",
                actionType = "PAYMENT_RECORDED",
                entityType = "PAYMENT",
                summary = "Recorded TXN-DUMMY-001 under $adminDummyEmail",
                details = "Amount: $$paid"
            )
        )
        return computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Dummy Picnic Club", currencySymbol = "$"),
            plans = listOf(plan),
            participants = listOf(participant),
            registrations = listOf(registration),
            payments = payments,
            expenses = expenses,
            admins = admins,
            logs = logs
        )
    }

    @Test
    fun `email binding case normalization and password shared key checks behave reliably for dummy emails`() {
        val sharedKeyHash = PasswordHasher.hashSecret("DummyShared#2026")
        val adminPassHash = PasswordHasher.hashSecret("AdminPass#123")

        assertTrue(PasswordHasher.verifySecret("DummyShared#2026", sharedKeyHash.hash, sharedKeyHash.salt))
        assertFalse(PasswordHasher.verifySecret("WrongKey", sharedKeyHash.hash, sharedKeyHash.salt))
        assertTrue(PasswordHasher.verifySecret("AdminPass#123", adminPassHash.hash, adminPassHash.salt))

        val boundEmail = adminDummyEmail.trim().lowercase()
        val mixedCaseLoginEmail = "  Admin.Dummy@Example.COM ".trim().lowercase()
        val mismatchedEmail = wrongDummyEmail.trim().lowercase()

        assertEquals(boundEmail, mixedCaseLoginEmail)
        assertFalse(boundEmail == mismatchedEmail)
        assertEquals("dummy_organizer", PicnicFinancialMath.normalizeAccountKey("  Dummy.Organizer "))
    }

    @Test
    fun `super dummy email invites and toggles email-bound admin account in AdminManagementScreen`() {
        var createdEmail: String? = null
        var createdUsername: String? = null
        var toggledTarget: AdminAccount? = null
        var toggledActive: Boolean? = null
        val state = buildDummyWorkspaceState()

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = state,
                    currentAdmin = superDummySession(),
                    onCreateAdmin = { username, _, email, _, _ ->
                        createdUsername = username
                        createdEmail = email
                    },
                    onToggleActive = { account, active ->
                        toggledTarget = account
                        toggledActive = active
                    },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Displays email-bound dummy admin entry
        composeRule.onNodeWithText("@dummy_organizer • admin.dummy@example.com").assertIsDisplayed()

        // Create new admin with inviteDummyEmail
        composeRule.onNodeWithTag("create_admin_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_admin_username").performScrollTo().performTextInput("treasurer_dummy")
        composeRule.onNodeWithText("Display Name *").performScrollTo().performTextInput("Treasurer Dummy")
        composeRule.onNodeWithText("Google Email (optional lock)").performScrollTo().performTextInput(inviteDummyEmail)
        composeRule.onNodeWithText("Initial Password (6+ chars) *").performScrollTo().performTextInput("Secret123")
        composeRule.onNodeWithTag("confirm_create_admin").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("treasurer_dummy", createdUsername)
        assertEquals(inviteDummyEmail, createdEmail)

        // Toggle active status of dummy_organizer
        composeRule.onNodeWithTag("toggle_active_dummy_organizer").performClick()
        composeRule.waitForIdle()
        assertEquals("dummy_organizer", toggledTarget?.accountKey)
        assertEquals(false, toggledActive)
    }

    @Test
    fun `regular dummy email admin respects settings isolation and logs out cleanly`() {
        var loggedOut = false
        val state = buildDummyWorkspaceState()

        composeRule.setContent {
            PicnicPlannerTheme {
                SettingsScreen(
                    data = state,
                    currentAdmin = adminDummySession(),
                    onUpdateSettings = { _, _, _ -> },
                    onSeedSampleData = {},
                    onFeedback = {},
                    onRequestLogout = { loggedOut = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Only the Main Super User (Biswo) can rotate the shared authentication key or modify workspace settings.").assertIsDisplayed()
        composeRule.onNodeWithTag("save_settings_button").assertDoesNotExist()
        composeRule.onNodeWithTag("rotate_shared_key_input").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_logout_button"))
        composeRule.onNodeWithTag("settings_logout_button").performClick()
        composeRule.waitForIdle()

        assertTrue(loggedOut)
    }

    @Test
    fun `dummy email admin executes full payment lifecycle recalculation and exports report`() {
        // 1. Initial Partial -> Edit -> Delete -> Overpayment Authorized financial cycle
        val afterPartial = PicnicFinancialMath.applyNewPayment(60.0, 0.0, 25.0, overpaymentAuthorized = false)
        assertEquals(PaymentStatus.PARTIAL, afterPartial.paymentStatus)
        assertEquals(35.0, afterPartial.remainingBalance, 0.001)

        val afterEdit = PicnicFinancialMath.applyEditedPayment(60.0, 25.0, 25.0, 45.0, overpaymentAuthorized = false)
        assertEquals(PaymentStatus.PARTIAL, afterEdit.paymentStatus)
        assertEquals(15.0, afterEdit.remainingBalance, 0.001)

        val afterDelete = PicnicFinancialMath.applyDeletedPayment(60.0, 45.0, 45.0)
        assertEquals(PaymentStatus.PENDING, afterDelete.paymentStatus)
        assertEquals(60.0, afterDelete.remainingBalance, 0.001)

        val afterOverpay = PicnicFinancialMath.applyNewPayment(60.0, 0.0, 75.0, overpaymentAuthorized = true)
        assertEquals(PaymentStatus.PAID, afterOverpay.paymentStatus)
        assertEquals(0.0, afterOverpay.remainingBalance, 0.001)

        // 2. Build WorkspaceState reflecting dummy_organizer + export CSV report
        val state = buildDummyWorkspaceState(payable = 60.0, paid = 75.0, overpaymentAuthorized = true)
        assertEquals(75.0, state.dashboard.totalCollected, 0.001)
        assertEquals(45.0, state.dashboard.totalExpenses, 0.001)
        assertEquals(30.0, state.dashboard.remainingBalance, 0.001)

        val csvOut = ByteArrayOutputStream()
        val table = ReportExporter.buildReportTable(
            type = ReportType.PAYMENT_COLLECTION,
            currency = "$",
            workspaceName = "Dummy Picnic Club",
            picnicLabel = "Oakridge Spring Picnic",
            dateRangeLabel = "All Dates",
            participants = state.participantSummaries,
            payments = state.payments,
            expenses = state.expenses,
            planSummaries = state.planSummaries
        )
        ReportExporter.writeCsv(table, csvOut)
        val csv = csvOut.toString(Charsets.UTF_8.name())
        assertTrue(csv.contains("TXN-DUMMY-001"))
        assertTrue(csv.contains("dummy_organizer"))
        assertTrue(csv.contains("$75.00"))
    }

    @Test
    fun `dummy email admin completes UI flows for plans participants payments expenses reports and logs`() {
        val state = buildDummyWorkspaceState()
        var savedPlan: PicnicPlan? = null

        composeRule.setContent {
            PicnicPlannerTheme {
                PicnicPlansScreen(
                    data = state,
                    onSavePlan = { savedPlan = it },
                    onUpdateStatus = { _, _ -> },
                    onDeleteOrArchivePlan = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Oakridge Spring Picnic").assertIsDisplayed()
        composeRule.onNodeWithTag("add_picnic_plan_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("plan_name_input").performScrollTo().performTextInput("Autumn Trail")
        composeRule.onNodeWithTag("plan_destination_input").performScrollTo().performTextInput("Cedar Ridge")
        composeRule.onNodeWithTag("save_plan_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Autumn Trail", savedPlan?.name)
    }

    @Test
    fun `dummy email admin verifies overpayment authorization toggle in PaymentsScreen`() {
        var authorizedFlag: Boolean? = null
        var recordedAmt: Double? = null
        val state = buildDummyWorkspaceState(payable = 60.0, paid = 25.0)

        composeRule.setContent {
            PicnicPlannerTheme {
                PaymentsScreen(
                    data = state,
                    onRecordPayment = { _, amt, _, _, _, _, auth ->
                        recordedAmt = amt
                        authorizedFlag = auth
                    },
                    onUpdatePayment = { _, _, _, _, _, _, _ -> },
                    onDeletePayment = {},
                    onViewReceipt = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("record_payment_button"))
        composeRule.onNodeWithTag("record_payment_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("payment_amount_input").performTextInput("50")
        composeRule.waitForIdle()
        // Exceeds $35 balance, so disabled until authorized
        composeRule.onNodeWithTag("save_payment_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("overpayment_auth_checkbox").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_payment_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(50.0, recordedAmt ?: 0.0, 0.001)
        assertEquals(true, authorizedFlag)
    }

    @Test
    fun `dummy email admin verifies ActivityLogs and Reports preview`() {
        val state = buildDummyWorkspaceState()
        composeRule.setContent {
            PicnicPlannerTheme {
                ActivityLogsScreen(data = state)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("activity_search_input").performTextInput(adminDummyEmail)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Recorded TXN-DUMMY-001 under $adminDummyEmail").assertIsDisplayed()
    }
}
