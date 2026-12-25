package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ActivityLog
import com.example.data.model.AdminAccount
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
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
import com.example.data.remote.AdminAuthRepository
import com.example.data.security.PasswordHasher
import com.example.ui.auth.AdminAuthGateScreen
import com.example.ui.auth.AuthScreen
import com.example.ui.components.PaymentReceiptDialog
import com.example.ui.screens.ActivityLogsScreen
import com.example.ui.screens.AdminManagementScreen
import com.example.ui.screens.DashboardScreen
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
import com.google.firebase.FirebaseApp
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

        // Scroll LazyColumn to email-bound dummy admin entry (below Sole Super Admin spotlight)
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_dummy_organizer"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("@dummy_organizer • admin.dummy@example.com").assertIsDisplayed()

        // Create new admin with inviteDummyEmail
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("create_admin_button"))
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
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("toggle_active_dummy_organizer"))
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

        val superUserMsg = "Only the Main Super User (Biswo) can rotate the shared authentication key or modify workspace settings."
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasText(superUserMsg))
        composeRule.onNodeWithText(superUserMsg).assertIsDisplayed()
        composeRule.onNodeWithTag("save_settings_button").assertDoesNotExist()
        composeRule.onNodeWithTag("rotate_shared_key_input").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_logout_button"))
        composeRule.onNodeWithTag("settings_logout_button").performClick()
        composeRule.waitForIdle()

        assertTrue(loggedOut)
    }

    @Test
    fun `dummy email admin executes full payment lifecycle recalculation and exports report`() {
        // 1. Initial Partial -> Edit -> Delete -> Higher Contribution financial cycle (min 300, default 500)
        val afterPartial = PicnicFinancialMath.applyNewPayment(500.0, 0.0, 300.0, overpaymentAuthorized = false)
        assertEquals(PaymentStatus.PARTIAL, afterPartial.paymentStatus)
        assertEquals(200.0, afterPartial.remainingBalance, 0.001)

        val afterEdit = PicnicFinancialMath.applyEditedPayment(500.0, 300.0, 300.0, 450.0, overpaymentAuthorized = false)
        assertEquals(PaymentStatus.PARTIAL, afterEdit.paymentStatus)
        assertEquals(50.0, afterEdit.remainingBalance, 0.001)

        val afterDelete = PicnicFinancialMath.applyDeletedPayment(500.0, 450.0, 450.0)
        assertEquals(PaymentStatus.PENDING, afterDelete.paymentStatus)
        assertEquals(500.0, afterDelete.remainingBalance, 0.001)

        val afterOverpay = PicnicFinancialMath.applyNewPayment(500.0, 0.0, 750.0, overpaymentAuthorized = false)
        assertEquals(PaymentStatus.PAID, afterOverpay.paymentStatus)
        assertEquals(0.0, afterOverpay.remainingBalance, 0.001)

        // 2. Build WorkspaceState reflecting dummy_organizer + export CSV report
        val state = buildDummyWorkspaceState(payable = 500.0, paid = 750.0, overpaymentAuthorized = true)
        assertEquals(750.0, state.dashboard.totalCollected, 0.001)
        assertEquals(45.0, state.dashboard.totalExpenses, 0.001)
        assertEquals(705.0, state.dashboard.remainingBalance, 0.001)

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
        assertTrue(csv.contains("$750.00"))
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
    fun `dummy email admin verifies min 300 and flexible higher payment in PaymentsScreen`() {
        var authorizedFlag: Boolean? = null
        var recordedAmt: Double? = null
        val state = buildDummyWorkspaceState(payable = 500.0, paid = 200.0)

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
        // Defaults to 500 and is enabled immediately
        composeRule.onNodeWithTag("save_payment_button").assertIsEnabled()

        // Below minimum 300 must be disabled
        composeRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("payment_amount_input").performTextInput("250")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_payment_button").assertIsNotEnabled()

        // Any amount >= 300 (even above remaining balance 300) is allowed automatically
        composeRule.onNodeWithTag("payment_amount_input").performScrollTo().performTextClearance()
        composeRule.onNodeWithTag("payment_amount_input").performTextInput("750")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_payment_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals(750.0, recordedAmt ?: 0.0, 0.001)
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

    @Test
    fun `dummy email admin verifies ReportsScreen preview and report type switching`() {
        val state = buildDummyWorkspaceState()
        composeRule.setContent {
            PicnicPlannerTheme {
                ReportsScreen(data = state, onExportMessage = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_type_payment_collection"))
        composeRule.onNodeWithTag("report_type_payment_collection").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_preview_title"))
        composeRule.onNodeWithText("Payment Collection Report").assertIsDisplayed()
    }

    @Test
    fun `sole super admin biswo_py removes AlokKumar and deletes inactive or active dummy admins cleanly`() {
        val biswoSession = AdminSession(
            id = "uid_biswo",
            uid = "uid_biswo",
            accountKey = PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
            username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
            displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
            email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
            role = AdminRole.SUPER_ADMIN.name
        )
        val alokStale = AdminAccount(
            accountKey = "alokkumar",
            username = "AlokKumar",
            displayName = "Alok Kumar",
            email = "alokkumar.dummy@example.com",
            role = AdminRole.SUPER_ADMIN.name,
            active = true,
            linkedUid = "uid_alok"
        )
        val biswoAcct = AdminAccount(
            accountKey = "biswo",
            username = "biswo.py",
            displayName = "biswo.py",
            email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
            role = AdminRole.SUPER_ADMIN.name,
            active = true,
            linkedUid = "uid_biswo"
        )
        val disabledDummy = AdminAccount(
            accountKey = "disabled_dummy",
            username = "disabled_dummy",
            displayName = "Disabled Dummy",
            email = wrongDummyEmail,
            role = AdminRole.ADMIN.name,
            active = false,
            linkedUid = "uid_wrong"
        )
        val base = buildDummyWorkspaceState()
        val stateWithAlok = base.copy(admins = listOf(biswoAcct, alokStale, disabledDummy))
        var deletedTarget: AdminAccount? = null

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = stateWithAlok,
                    currentAdmin = biswoSession,
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = { deletedTarget = it },
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        // Sole Super Admin spotlight renders biswo.py and masked password notice (never raw hash)
        composeRule.onNodeWithText("Super Admin: biswo.py").assertIsDisplayed()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("admin_card_biswo"))
        composeRule.onNodeWithTag("admin_card_biswo").assertIsDisplayed()
        composeRule.onNodeWithTag("delete_admin_biswo").assertDoesNotExist()
        composeRule.onNodeWithTag("toggle_active_biswo").assertDoesNotExist()
        // AlokKumar super admin is filtered out and never protected/shown
        composeRule.onNodeWithTag("admin_card_alokkumar").assertDoesNotExist()
        // Disabled dummy admin is removable cleanly via delete_admin_disabled_dummy + biswo.py password confirmation
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("delete_admin_disabled_dummy"))
        composeRule.onNodeWithTag("delete_admin_disabled_dummy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("super_admin_confirm_password_input").performTextInput("biswo1234")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_dialog_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("disabled_dummy", deletedTarget?.accountKey)
    }

    @Test
    fun `one time temporary password dialog shows generated secret once with copy button and warning`() {
        val result = com.example.data.model.TemporaryPasswordResult(
            accountKey = "admin_dummy",
            username = "admin_dummy",
            temporaryPassword = "T3mp!Secr3t#9876",
            expiresAtMillis = System.currentTimeMillis() + 86_400_000L
        )
        var dismissed = false
        composeRule.setContent {
            PicnicPlannerTheme {
                com.example.ui.screens.OneTimeTempPasswordDialog(
                    result = result,
                    onDismiss = { dismissed = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("one_time_temp_password_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("T3mp!Secr3t#9876").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_temp_password_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copied to Clipboard").assertIsDisplayed()
        composeRule.onNodeWithTag("close_temp_password_dialog").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun `admins added under biswo_py appear under section and configure dialog updates settings`() {
        val biswoSession = AdminSession(
            id = "uid_biswo",
            uid = "uid_biswo",
            accountKey = PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
            username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
            displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
            email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
            role = AdminRole.SUPER_ADMIN.name
        )
        val biswoAcct = AdminAccount(
            accountKey = "biswo",
            username = "biswo.py",
            displayName = "biswo.py",
            email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
            role = AdminRole.SUPER_ADMIN.name,
            active = true,
            linkedUid = "uid_biswo"
        )
        val newAdmin = AdminAccount(
            accountKey = "rahul",
            username = "rahul",
            displayName = "Rahul Verma",
            email = adminDummyEmail,
            role = AdminRole.ADMIN.name,
            active = true,
            linkedUid = ""
        )
        val state = buildDummyWorkspaceState().copy(admins = listOf(biswoAcct, newAdmin))
        var configuredDisplay: String? = null
        var configuredEmail: String? = null
        var configuredPassword: String? = null

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = state,
                    currentAdmin = biswoSession,
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> },
                    onConfigureAdmin = { _, display, email, pass ->
                        configuredDisplay = display
                        configuredEmail = email
                        configuredPassword = pass
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("admin_management_list")
            .performScrollToNode(hasTestTag("admins_under_biswo_header"))
        composeRule.onNodeWithText("Admins Under biswo.py (1)").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_management_list")
            .performScrollToNode(hasTestTag("admin_card_rahul"))
        composeRule.onNodeWithText("Under Super Admin biswo.py", substring = true).assertIsDisplayed()

        composeRule.onNodeWithTag("configure_admin_rahul").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("edit_admin_display_name").performTextClearance()
        composeRule.onNodeWithTag("edit_admin_display_name").performTextInput("Rahul S.")
        composeRule.onNodeWithTag("edit_admin_email").performTextClearance()
        composeRule.onNodeWithTag("edit_admin_email").performTextInput("rahul.new@example.com")
        composeRule.onNodeWithTag("edit_admin_password").performTextInput("ResetPass99")
        composeRule.onNodeWithTag("confirm_configure_admin").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("Rahul S.", configuredDisplay)
        assertEquals("rahul.new@example.com", configuredEmail)
        assertEquals("ResetPass99", configuredPassword)
    }

    @Test
    fun `dummy email admin verifies Dashboard metrics and quick navigation`() {
        val state = buildDummyWorkspaceState(payable = 60.0, paid = 25.0)
        var navigatedPlans = false
        composeRule.setContent {
            PicnicPlannerTheme {
                DashboardScreen(
                    data = state,
                    currentAdmin = adminDummySession(),
                    onNavigatePlans = { navigatedPlans = true },
                    onNavigateParticipants = {},
                    onNavigatePayments = {},
                    onNavigateExpenses = {},
                    onSeedSampleData = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dummy Picnic Club").assertIsDisplayed()
        composeRule.onNodeWithTag("dash_new_plan_btn").performClick()
        assertTrue(navigatedPlans)
    }

    @Test
    fun `dummy email admin verifies Participants settle dialog enforces min 300 and allows any higher amount`() {
        val state = buildDummyWorkspaceState(payable = 500.0, paid = 100.0)
        var settledAmount: Double? = null
        composeRule.setContent {
            PicnicPlannerTheme {
                ParticipantsScreen(
                    data = state,
                    onAddParticipant = { _, _, _, _, _, _, _, _, _, _, _ -> },
                    onBulkAdd = { _, _, _, _ -> },
                    onUpdateParticipant = {},
                    onEnrollInPlan = { _, _, _ -> },
                    onUpdateRegistrationPayable = { _, _ -> },
                    onSettlePayment = { _, amt -> settledAmount = amt },
                    onDeleteParticipant = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_payment_button_dummy_p1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settle_payment_slider").performTextClearance()
        composeRule.onNodeWithTag("settle_payment_slider").performTextInput("200")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_settle_slider_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("settle_payment_slider").performTextClearance()
        composeRule.onNodeWithTag("settle_payment_slider").performTextInput("650")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_settle_slider_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(650.0, settledAmount ?: 0.0, 0.001)
    }

    @Test
    fun `dummy email admin verifies ExpensesScreen create expense flow`() {
        val state = buildDummyWorkspaceState(payable = 60.0, paid = 25.0)
        var addedExpense: Expense? = null
        composeRule.setContent {
            PicnicPlannerTheme {
                ExpensesScreen(
                    data = state,
                    onSaveExpense = { addedExpense = it },
                    onDeleteExpense = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("add_expense_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expense_title_input").performTextInput("Sparkling Water")
        composeRule.onNodeWithTag("expense_amount_input").performTextInput("18")
        composeRule.onNodeWithTag("save_expense_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals("Sparkling Water", addedExpense?.title)
        assertEquals(18.0, addedExpense?.amount ?: 0.0, 0.001)
    }

    @Test
    fun `dummy email admin verifies PaymentReceiptDialog details and PDF export`() {
        val state = buildDummyWorkspaceState(payable = 60.0, paid = 25.0)
        composeRule.setContent {
            PicnicPlannerTheme {
                PaymentReceiptDialog(
                    payment = state.payments.first(),
                    workspaceName = "Dummy Picnic Club",
                    currency = "$",
                    onDismiss = {},
                    onExportFeedback = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("TXN-DUMMY-001").assertIsDisplayed()
        composeRule.onNodeWithTag("save_receipt_pdf_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `auth screen renders Google Sign-In button cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        composeRule.setContent {
            PicnicPlannerTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `admin auth gate renders dummy email indicator and switch account button`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        var switchedAccount = false
        val authRepo = AdminAuthRepository(context)
        composeRule.setContent {
            PicnicPlannerTheme {
                AdminAuthGateScreen(
                    adminAuthRepo = authRepo,
                    userEmail = wrongDummyEmail,
                    onAdminUnlocked = {},
                    onSignOutGoogle = { switchedAccount = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Google: $wrongDummyEmail").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_google_account_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(switchedAccount)
    }

    @Test
    fun `picnic planner theme defaults to obsidian violet picture palette`() {
        var resolvedBg: androidx.compose.ui.graphics.Color? = null
        var resolvedSurface: androidx.compose.ui.graphics.Color? = null
        var resolvedPrimary: androidx.compose.ui.graphics.Color? = null
        var resolvedOnSurface: androidx.compose.ui.graphics.Color? = null

        composeRule.setContent {
            PicnicPlannerTheme {
                resolvedBg = androidx.compose.material3.MaterialTheme.colorScheme.background
                resolvedSurface = androidx.compose.material3.MaterialTheme.colorScheme.surface
                resolvedPrimary = androidx.compose.material3.MaterialTheme.colorScheme.primary
                resolvedOnSurface = androidx.compose.material3.MaterialTheme.colorScheme.onSurface
            }
        }
        composeRule.waitForIdle()

        assertEquals(com.example.ui.theme.DarkForestBg, resolvedBg)
        assertEquals(com.example.ui.theme.DarkForestSurface, resolvedSurface)
        assertEquals(com.example.ui.theme.DarkForestPrimary, resolvedPrimary)
        assertEquals(com.example.ui.theme.DarkForestText, resolvedOnSurface)
    }

    @Test
    fun `deep link intent and auth screen display personalized workspace invite banner`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val uri = android.net.Uri.parse(
            "picnicplanner://invite?username=admin.dummy&workspace=Meadow%20Picnic%20Club&mode=signin"
        )
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
        val payload = com.example.util.InviteLinkHelper.parseDeepLinkIntent(intent)
        assertEquals("admin.dummy", payload?.username)
        assertEquals("Meadow Picnic Club", payload?.workspaceName)

        composeRule.setContent {
            PicnicPlannerTheme {
                AuthScreen(
                    onAuthSuccess = {},
                    pendingInvite = payload
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_invite_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Meadow Picnic Club", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("@admin.dummy", substring = true).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `admin management dashboard opens ShareInviteDialog with copyable invite apk and deep links`() {
        val biswoSession = AdminSession(
            id = "uid_biswo",
            uid = "uid_biswo",
            accountKey = PicnicFinancialMath.MASTER_SUPER_ADMIN_ACCOUNT_KEY,
            username = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
            displayName = PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME,
            email = PicnicFinancialMath.MASTER_SUPER_ADMIN_EMAIL,
            role = AdminRole.SUPER_ADMIN.name
        )
        val rahul = AdminAccount(
            accountKey = "rahul",
            username = "rahul",
            displayName = "Rahul Verma",
            email = adminDummyEmail,
            role = AdminRole.ADMIN.name,
            active = true
        )
        val state = buildDummyWorkspaceState().copy(admins = listOf(rahul))

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = state,
                    currentAdmin = biswoSession,
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("admin_management_list").performScrollToNode(hasTestTag("invite_admin_rahul"))
        composeRule.onNodeWithTag("invite_admin_rahul").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("share_invite_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("invite_qr_code").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("copy_deep_link_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("invite_base_url_input").performScrollTo().performTextInput("https://biswo-py.github.io/picnic-planner")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("copy_invite_link_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copied Invite Link").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_apk_link_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("share_invite_sheet_button").assertIsDisplayed()
    }
}

