package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.example.data.model.SharedAuthSettings
import com.example.data.remote.BulkParticipantEntry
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PicnicScreensRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun superAdminSession() = AdminSession(
        id = "uid_super",
        uid = "uid_super",
        accountKey = "superadmin",
        username = "superadmin",
        displayName = "Chief Organizer",
        role = AdminRole.SUPER_ADMIN.name
    )

    private fun regularAdminSession() = AdminSession(
        id = "uid_admin2",
        uid = "uid_admin2",
        accountKey = "helper",
        username = "helper",
        displayName = "Helper Admin",
        role = AdminRole.ADMIN.name
    )

    private fun sampleWorkspaceState(): WorkspaceDataState {
        val plan = PicnicPlan(
            id = "plan1",
            name = "Emerald Lake Retreat",
            destination = "Emerald Park",
            picnicDate = "2026-12-28",
            startTime = "08:00 AM",
            returnTime = "06:00 PM",
            estimatedBudget = 600.0,
            perPersonContribution = 60.0,
            status = PicnicStatus.UPCOMING.name
        )
        val p1 = Participant(id = "p1", fullName = "Clara Bennett", phone = "555-0101", registrationDate = "2026-12-01")
        val p2 = Participant(id = "p2", fullName = "Marcus Vance", phone = "555-0102", registrationDate = "2026-12-02")
        val regs = listOf(
            PicnicParticipant(
                id = "r1",
                picnicPlanId = plan.id,
                picnicPlanName = plan.name,
                participantId = p1.id,
                participantName = p1.fullName,
                amountPayable = 60.0,
                amountPaid = 60.0,
                remainingBalance = 0.0,
                paymentStatus = PaymentStatus.PAID.name,
                active = true
            ),
            PicnicParticipant(
                id = "r2",
                picnicPlanId = plan.id,
                picnicPlanName = plan.name,
                participantId = p2.id,
                participantName = p2.fullName,
                amountPayable = 60.0,
                amountPaid = 25.0,
                remainingBalance = 35.0,
                paymentStatus = PaymentStatus.PARTIAL.name,
                active = true
            )
        )
        val payments = listOf(
            Payment(
                id = "pay1",
                transactionCode = "TXN-20261205-A101",
                picnicPlanId = plan.id,
                picnicPlanName = plan.name,
                participantId = p1.id,
                participantName = p1.fullName,
                registrationId = "r1",
                amount = 60.0,
                paymentDate = "2026-12-05",
                method = PaymentMethod.UPI.name,
                recordedByUsername = "superadmin"
            )
        )
        val expenses = listOf(
            Expense(
                id = "exp1",
                title = "Charter Bus",
                category = ExpenseCategory.TRANSPORTATION.name,
                amount = 40.0,
                expenseDate = "2026-12-06",
                paidTo = "Greenline",
                picnicPlanId = plan.id,
                picnicPlanName = plan.name,
                addedByUsername = "superadmin"
            )
        )
        val admins = listOf(
            AdminAccount(accountKey = "superadmin", username = "superadmin", displayName = "Chief Organizer", role = AdminRole.SUPER_ADMIN.name, active = true, linkedUid = "uid_super"),
            AdminAccount(accountKey = "helper", username = "helper", displayName = "Helper Admin", role = AdminRole.ADMIN.name, active = true, linkedUid = "")
        )
        val logs = listOf(
            ActivityLog(id = "log1", adminUsername = "superadmin", actionType = "PAYMENT_RECORDED", entityType = "PAYMENT", summary = "Recorded TXN-20261205-A101", details = "Clara paid $60"),
            ActivityLog(id = "log2", adminUsername = "helper", actionType = "PLAN_CREATED", entityType = "PICNIC_PLAN", summary = "Created Emerald Lake Retreat", details = "Status: Upcoming")
        )
        return computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Meadow Picnic Club", currencySymbol = "$"),
            plans = listOf(plan),
            participants = listOf(p1, p2),
            registrations = regs,
            payments = payments,
            expenses = expenses,
            admins = admins,
            logs = logs
        )
    }

    @Test
    fun `dashboard displays metrics and handles empty seed and navigation actions`() {
        var seeded = false
        var navigatedPayments = false
        var navigatedPlans = false

        val emptyState = computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Meadow Club", currencySymbol = "$"),
            plans = emptyList(),
            participants = emptyList(),
            registrations = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            admins = emptyList(),
            logs = emptyList()
        )

        composeRule.setContent {
            PicnicPlannerTheme {
                DashboardScreen(
                    data = emptyState,
                    currentAdmin = superAdminSession(),
                    onNavigatePlans = { navigatedPlans = true },
                    onNavigateParticipants = {},
                    onNavigatePayments = { navigatedPayments = true },
                    onNavigateExpenses = {},
                    onSeedSampleData = { seeded = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Meadow Club").assertIsDisplayed()
        composeRule.onNodeWithTag("dash_record_payment_btn").performClick()
        composeRule.onNodeWithTag("dash_new_plan_btn").performClick()
        composeRule.onNodeWithTag("empty_state_action_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(navigatedPayments)
        assertTrue(navigatedPlans)
        assertTrue(seeded)
    }

    @Test
    fun `picnic plans screen supports creating plans viewing details and updating status`() {
        var savedPlan: PicnicPlan? = null
        var updatedStatus: PicnicStatus? = null
        val state = sampleWorkspaceState()

        composeRule.setContent {
            PicnicPlannerTheme {
                PicnicPlansScreen(
                    data = state,
                    onSavePlan = { savedPlan = it },
                    onUpdateStatus = { _, status -> updatedStatus = status },
                    onDeleteOrArchivePlan = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Create plan
        composeRule.onNodeWithTag("add_picnic_plan_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("plan_name_input").performTextInput("Sunny Creek Gathering")
        composeRule.onNodeWithTag("plan_destination_input").performTextInput("Sunny Creek Meadow")
        composeRule.onNodeWithTag("save_plan_button").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedPlan)
        assertEquals("Sunny Creek Gathering", savedPlan?.name)
        assertEquals("Sunny Creek Meadow", savedPlan?.destination)

        // Open plan details & change status
        composeRule.onNodeWithTag("plan_card_plan1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("detail_status_COMPLETED").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(PicnicStatus.COMPLETED, updatedStatus)
    }

    @Test
    fun `participants screen enforces duplicate warning supports single and bulk add payment confirmation slider and search`() {
        var addedName: String? = null
        var bulkEntries: List<BulkParticipantEntry> = emptyList()
        var settledAmount: Double? = null
        val state = sampleWorkspaceState()

        composeRule.setContent {
            PicnicPlannerTheme {
                ParticipantsScreen(
                    data = state,
                    onAddParticipant = { name, _, _, _, _, _, _, _, _, _, _ -> addedName = name },
                    onBulkAdd = { entries, _, _, _ -> bulkEntries = entries },
                    onUpdateParticipant = {},
                    onEnrollInPlan = { _, _, _ -> },
                    onUpdateRegistrationPayable = { _, _ -> },
                    onSettlePayment = { _, amt -> settledAmount = amt },
                    onDeleteParticipant = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Search filter & Payment Confirmation Slider on People card
        composeRule.onNodeWithTag("participant_search_input").performTextInput("Marcus")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("participant_card_p2").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_payment_button_p2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settle_payment_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_settle_slider_button").performClick()
        composeRule.waitForIdle()
        assertEquals(35.0, settledAmount ?: 0.0, 0.001)

        // Add person with duplicate warning check then valid unique name
        composeRule.onNodeWithTag("add_participant_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("participant_name_input").performTextInput("Clara Bennett")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Warning: A participant named 'Clara Bennett' already exists.").assertIsDisplayed()
        composeRule.onNodeWithTag("participant_name_input").performTextClearance()
        composeRule.onNodeWithTag("participant_name_input").performTextInput("Nadia Stone")
        composeRule.onNodeWithTag("save_participant_button").performClick()
        composeRule.waitForIdle()
        assertEquals("Nadia Stone", addedName)

        // Bulk add
        composeRule.onNodeWithTag("bulk_add_participant_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bulk_participants_input").performTextInput("Alice Carter, 555-0199, Veg\nBob Lee, 555-0188")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 valid participant(s) detected").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_bulk_add_button").performClick()
        composeRule.waitForIdle()
        assertEquals(2, bulkEntries.size)
        assertEquals("Alice Carter", bulkEntries[0].fullName)
    }

    @Test
    fun `payments screen blocks unauthorized overpayment and records valid payment and opens receipt`() {
        var recordedAmount: Double? = null
        var receiptRequested: Payment? = null
        val state = sampleWorkspaceState()

        composeRule.setContent {
            PicnicPlannerTheme {
                PaymentsScreen(
                    data = state,
                    onRecordPayment = { _, amt, _, _, _, _, _ -> recordedAmount = amt },
                    onUpdatePayment = { _, _, _, _, _, _, _ -> },
                    onDeletePayment = {},
                    onViewReceipt = { receiptRequested = it }
                )
            }
        }
        composeRule.waitForIdle()

        // Receipt action (scroll payment card into viewport first)
        composeRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("payment_card_pay1"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("receipt_btn_pay1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("TXN-20261205-A101", receiptRequested?.transactionCode)

        // Scroll back to record payment button & test overpayment guard
        composeRule.onNodeWithTag("payments_list").performScrollToNode(hasTestTag("record_payment_button"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("record_payment_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("payment_amount_input").performTextClearance()
        composeRule.onNodeWithTag("payment_amount_input").performTextInput("500")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_payment_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("payment_amount_input").performTextClearance()
        composeRule.onNodeWithTag("payment_amount_input").performTextInput("20")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("save_payment_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(20.0, recordedAmount ?: 0.0, 0.001)
    }

    @Test
    fun `payment receipt dialog renders transaction summary and export actions`() {
        val payment = sampleWorkspaceState().payments.first()
        composeRule.setContent {
            PicnicPlannerTheme {
                PaymentReceiptDialog(
                    payment = payment,
                    workspaceName = "Meadow Picnic Club",
                    currency = "$",
                    onDismiss = {},
                    onExportFeedback = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Payment Receipt").assertIsDisplayed()
        composeRule.onNodeWithText("TXN-20261205-A101").assertIsDisplayed()
        composeRule.onNodeWithTag("save_receipt_pdf_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("share_receipt_pdf_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `expenses screen validates and saves new expense and deletes existing expense`() {
        var savedExpense: Expense? = null
        var deletedExpense: Expense? = null
        val state = sampleWorkspaceState()

        composeRule.setContent {
            PicnicPlannerTheme {
                ExpensesScreen(
                    data = state,
                    onSaveExpense = { savedExpense = it },
                    onDeleteExpense = { deletedExpense = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("add_expense_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("expense_title_input").performTextInput("Canopy Rentals")
        composeRule.onNodeWithTag("expense_amount_input").performTextInput("75")
        composeRule.onNodeWithTag("save_expense_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertNotNull(savedExpense)
        assertEquals("Canopy Rentals", savedExpense?.title)
        assertEquals(75.0, savedExpense?.amount ?: 0.0, 0.001)

        // Delete confirmation
        composeRule.onNodeWithContentDescription("Delete expense").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_dialog_button").performClick()
        composeRule.waitForIdle()
        assertEquals("exp1", deletedExpense?.id)
    }

    @Test
    fun `reports screen switches report types and updates live table preview`() {
        val state = sampleWorkspaceState()
        composeRule.setContent {
            PicnicPlannerTheme {
                ReportsScreen(data = state, onExportMessage = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_preview_title"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Picnic-Wise Financial Summary").assertIsDisplayed()

        composeRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_type_expense_report"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_type_expense_report").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("export_pdf_button"))
        composeRule.onNodeWithTag("export_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("export_excel_button").assertIsDisplayed()
        composeRule.onNodeWithTag("export_csv_button").assertIsDisplayed()

        composeRule.onNodeWithTag("reports_list").performScrollToNode(hasTestTag("report_preview_title"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Picnic Expense Report").assertIsDisplayed()
    }

    @Test
    fun `admin management screen enforces super admin controls vs regular admin`() {
        val state = sampleWorkspaceState()

        // Regular admin cannot create admins
        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = state,
                    currentAdmin = regularAdminSession(),
                    onCreateAdmin = { _, _, _, _, _ -> },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_admin_button").assertDoesNotExist()
        composeRule.onNodeWithTag("change_password_button").assertIsDisplayed()
    }

    @Test
    fun `admin management screen allows super admin to create admin and change password`() {
        val state = sampleWorkspaceState()
        var createdUsername: String? = null
        var createdRole: AdminRole? = null

        composeRule.setContent {
            PicnicPlannerTheme {
                AdminManagementScreen(
                    data = state,
                    currentAdmin = superAdminSession(),
                    onCreateAdmin = { user, _, _, role, _ ->
                        createdUsername = user
                        createdRole = role
                    },
                    onToggleActive = { _, _ -> },
                    onDeleteAdmin = {},
                    onChangePassword = { _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("create_admin_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_admin_username").performTextInput("treasurer")
        composeRule.onNodeWithText("Display Name *").performTextInput("Jordan Reed")
        composeRule.onNodeWithText("Initial Password (6+ chars) *").performTextInput("Secret123")
        composeRule.onNodeWithTag("confirm_create_admin").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        assertEquals("treasurer", createdUsername)
        assertEquals(AdminRole.ADMIN, createdRole)
    }

    @Test
    fun `activity logs screen filters audit entries by query`() {
        val state = sampleWorkspaceState()
        composeRule.setContent {
            PicnicPlannerTheme {
                ActivityLogsScreen(data = state)
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("activity_search_input").performTextInput("TXN-20261205-A101")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Recorded TXN-20261205-A101").assertIsDisplayed()
    }

    @Test
    fun `settings screen updates workspace settings and triggers logout`() {
        val state = sampleWorkspaceState()
        var updatedWorkspace: String? = null
        var rotatedKey: String? = null
        var logoutRequested = false

        composeRule.setContent {
            PicnicPlannerTheme {
                SettingsScreen(
                    data = state,
                    currentAdmin = superAdminSession(),
                    onUpdateSettings = { name, _, key ->
                        updatedWorkspace = name
                        rotatedKey = key
                    },
                    onSeedSampleData = {},
                    onFeedback = {},
                    onRequestLogout = { logoutRequested = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("rotate_shared_key_input").performScrollTo().performTextInput("NewSharedKey99")
        composeRule.onNodeWithTag("save_settings_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_logout_button"))
        composeRule.onNodeWithTag("settings_logout_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Meadow Picnic Club", updatedWorkspace)
        assertEquals("NewSharedKey99", rotatedKey)
        assertTrue(logoutRequested)
    }

    @Test
    fun `settings screen toggles dark theme and subtle lavender petal rain controls`() {
        val state = sampleWorkspaceState()
        var darkThemeEnabled = true
        var petalRainEnabled = true

        composeRule.setContent {
            PicnicPlannerTheme(darkTheme = darkThemeEnabled) {
                SettingsScreen(
                    data = state,
                    currentAdmin = regularAdminSession(),
                    onUpdateSettings = { _, _, _ -> },
                    onSeedSampleData = {},
                    onFeedback = {},
                    onRequestLogout = {},
                    isDarkTheme = darkThemeEnabled,
                    onToggleDarkTheme = { darkThemeEnabled = it },
                    isPetalRainEnabled = petalRainEnabled,
                    onTogglePetalRain = { petalRainEnabled = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_mode_switch").performClick()
        composeRule.onNodeWithTag("petal_rain_switch").performClick()
        composeRule.waitForIdle()

        assertEquals(false, darkThemeEnabled)
        assertEquals(false, petalRainEnabled)
    }
}
