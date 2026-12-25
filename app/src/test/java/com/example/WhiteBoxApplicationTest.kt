package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import com.example.data.map.GeoPoint
import com.example.data.map.MapError
import com.example.data.map.MapLayer
import com.example.data.map.MapMarker
import com.example.data.map.MapMarkerKind
import com.example.data.map.MapPreferencesStore
import com.example.data.map.MapTileDiskCache
import com.example.data.map.NavigationMath
import com.example.data.map.NavigationRoute
import com.example.data.map.NavigationService
import com.example.data.map.OdishaPlacesDirectory
import com.example.data.map.RoutePreference
import com.example.data.map.RouteStep
import com.example.data.map.SmartMapSearchEngine
import com.example.data.model.ActivityLog
import com.example.data.model.AdminAccount
import com.example.data.model.AdminAccountStatus
import com.example.data.model.AdminPermission
import com.example.data.model.AdminRole
import com.example.data.model.AdminSession
import com.example.data.model.AttendanceStatus
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.Participant
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PaymentValidationResult
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicParticipant
import com.example.data.model.PicnicPlan
import com.example.data.model.PicnicStatus
import com.example.data.model.SharedAuthSettings
import com.example.data.remote.AdminAccountListBuilder
import com.example.data.remote.OperationType
import com.example.data.remote.TrustedDeviceRecord
import com.example.data.remote.TrustedDeviceRepository
import com.example.data.remote.TrustedDeviceStatus
import com.example.data.remote.handleFirestoreError
import com.example.data.security.PasswordHasher
import com.example.data.security.TrustedDeviceStore
import com.example.ui.screens.NavigationMapScreen
import com.example.ui.theme.AppTheme
import com.example.ui.theme.PicnicPlannerTheme
import com.example.ui.viewmodel.computeWorkspaceState
import com.example.util.ExportFormat
import com.example.util.InviteLinkHelper
import com.example.util.InviteMode
import com.example.util.QrCodeGenerator
import com.example.util.ReportExporter
import com.example.util.ReportType
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.Date
import java.util.zip.ZipInputStream

/**
 * Comprehensive White-Box Test Suite inspecting internal branches, boundary conditions,
 * cryptographic state transitions, RBAC / governance constraints, financial invariants,
 * report/QR/deep-link encoders, Firestore rules contracts, and Odisha map paths.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WhiteBoxApplicationTest {

    @get:Rule
    val composeRule = createComposeRule()

    // =========================================================================
    // 1. SECURITY & CRYPTOGRAPHY WHITE-BOX TESTS (PasswordHasher & TrustedDeviceStore)
    // =========================================================================

    @Test
    fun whiteBox_passwordHasher_exercisesArgon2idPbkdf2MalformedBranchesAndValidation() {
        // Argon2id encoded format: argon2id$2$16384$1$<base64>
        val hashed = PasswordHasher.hashSecret("Picnic@2026")
        assertTrue(hashed.hash.startsWith("argon2id$2$16384$1$"))
        assertEquals(5, hashed.hash.split("$").size)
        assertFalse(PasswordHasher.needsRehash(hashed.hash))
        assertTrue(PasswordHasher.verifySecret("Picnic@2026", hashed.hash, hashed.salt))
        assertFalse(PasswordHasher.verifySecret("Wrong@2026", hashed.hash, hashed.salt))

        // Legacy PBKDF2 upgrade detection & verification branch
        val legacy = PasswordHasher.hashLegacyPbkdf2ForTest("LegacyPass1")
        assertTrue(PasswordHasher.needsRehash(legacy.hash))
        assertTrue(PasswordHasher.verifySecret("LegacyPass1", legacy.hash, legacy.salt))
        assertFalse(PasswordHasher.verifySecret("LegacyPass2", legacy.hash, legacy.salt))

        // Empty & malformed input branches must safely return false (never crash)
        assertFalse(PasswordHasher.verifySecret("", hashed.hash, hashed.salt))
        assertFalse(PasswordHasher.verifySecret("abc", "", hashed.salt))
        assertFalse(PasswordHasher.verifySecret("abc", hashed.hash, ""))
        assertFalse(PasswordHasher.verifySecret("abc", "argon2id\$2\$16384", hashed.salt)) // wrong segment count
        assertFalse(PasswordHasher.verifySecret("abc", "argon2id\$bad\$16384\$1\$AAAA", hashed.salt)) // non-numeric iterations
        assertFalse(PasswordHasher.verifySecret("abc", "argon2id\$0\$16384\$0\$AAAA", hashed.salt)) // invalid Argon2 params caught
        assertFalse(PasswordHasher.verifySecret("abc", "argon2id\$2\$16384\$1\$!!!notbase64!!!", "!!!bad_salt!!!"))

        // Password strength rules branch coverage (length, upper, lower, digit)
        assertNotNull(PasswordHasher.validateStrongPassword("Ab1"))
        assertNotNull(PasswordHasher.validateStrongPassword("lowercase1"))
        assertNotNull(PasswordHasher.validateStrongPassword("UPPERCASE1"))
        assertNotNull(PasswordHasher.validateStrongPassword("NoDigitsHere"))
        assertNull(PasswordHasher.validateStrongPassword("ValidPass1"))

        // Temporary password generator minimum length clamping (<14 -> 14) & character diversity
        val tempShortReq = PasswordHasher.generateTemporaryPassword(length = 4)
        assertEquals(14, tempShortReq.length)
        assertNull(PasswordHasher.validateStrongPassword(tempShortReq))
        assertTrue(tempShortReq.any { !it.isLetterOrDigit() })
    }

    @Test
    fun whiteBox_trustedDeviceStore_exercisesConstantTimeEqualsEdgeCasesAndKeystoreFallback() {
        assertFalse(TrustedDeviceStore.constantTimeEquals("", ""))
        assertFalse(TrustedDeviceStore.constantTimeEquals("   ", "   "))
        assertFalse(TrustedDeviceStore.constantTimeEquals("abc", "abcd"))
        assertTrue(TrustedDeviceStore.constantTimeEquals("ABCDEF01", "abcdef01"))

        val ctx = RuntimeEnvironment.getApplication()
        val prefs = ctx.getSharedPreferences("wb_trusted_device_prefs", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val store = TrustedDeviceStore(prefs, useAndroidKeystore = false)

        assertFalse(store.hasLocalToken())
        assertNull(store.currentDeviceTokenHashOrNull())
        assertFalse(store.matchesServerHash(null))
        assertFalse(store.matchesServerHash("   "))

        val createdHash = store.getOrCreateDeviceTokenHash()
        assertTrue(store.hasLocalToken())
        assertTrue(store.matchesServerHash(createdHash.uppercase()))
        assertFalse(store.matchesServerHash("0".repeat(64)))

        store.clearLocalToken()
        assertFalse(store.hasLocalToken())
        assertFalse(store.matchesServerHash(createdHash))

        // Verify TrustedDeviceRepository status evaluation with blank email & expired states
        val record = TrustedDeviceRecord(
            id = "trusted_device",
            deviceTokenHash = createdHash,
            deviceLabel = "Pixel",
            ownerUid = "u1",
            ownerEmail = "biswoprakash337@gmail.com"
        )
        assertTrue(TrustedDeviceRepository.evaluateStatus(record, "", store) is TrustedDeviceStatus.OtherDeviceTrusted)
        assertTrue(TrustedDeviceRepository.evaluateStatus(record.copy(deviceTokenHash = ""), "biswoprakash337@gmail.com", store) is TrustedDeviceStatus.NoneRegistered)
    }

    // =========================================================================
    // 2. ADMIN GOVERNANCE, RBAC & ACCOUNT MERGE WHITE-BOX TESTS
    // =========================================================================

    @Test
    fun whiteBox_adminAccountListBuilder_exercisesNormalizationRedactionAndOrphanSynthesis() {
        val biswoAccount = AdminAccount(
            id = "biswo",
            accountKey = "biswo",
            username = "wrong_name",
            displayName = "Chief Organizer",
            email = "BiswoPrakash337@gmail.com",
            role = AdminRole.ADMIN.name, // intentionally wrong in DB doc
            active = false,              // intentionally wrong in DB doc
            status = AdminAccountStatus.SUSPENDED.name,
            passwordHash = "sensitive_secret_hash",
            passwordSalt = "sensitive_salt"
        )
        val spoofedSuperAdmin = AdminAccount(
            id = "rohan",
            accountKey = "rohan",
            username = "rohan",
            displayName = "",
            email = "rohan@example.com",
            role = AdminRole.SUPER_ADMIN.name, // must be demoted to ADMIN!
            passwordHash = "hash2",
            passwordSalt = "salt2"
        )
        val blankGarbageRow = AdminAccount(id = "", accountKey = "", username = "", email = "")
        val softDeleted = AdminAccount(
            id = "deleted_user",
            accountKey = "deleted_user",
            username = "deleted_user",
            deletedAt = Timestamp(Date()),
            passwordHash = "h",
            passwordSalt = "s"
        )

        val alokOrphanSession = AdminSession(
            id = "uid_alok",
            uid = "uid_alok",
            accountKey = "alok_kumar",
            username = "AlokKumar",
            email = "alokkumar@example.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        val activeOrphanSession = AdminSession(
            id = "uid_meera",
            uid = "uid_meera",
            accountKey = "",
            username = "meera.odisha",
            displayName = "Meera",
            email = "Meera@Example.com",
            role = AdminRole.SUPER_ADMIN.name // orphan cannot self-elevate to super admin
        )
        val rohanSession = AdminSession(
            id = "uid_rohan",
            uid = "uid_rohan",
            accountKey = "rohan",
            username = "rohan",
            email = "rohan@example.com"
        )

        val merged = AdminAccountListBuilder.mergeAccountsAndSessions(
            accounts = listOf(spoofedSuperAdmin, blankGarbageRow, softDeleted, biswoAccount),
            sessions = listOf(alokOrphanSession, activeOrphanSession, rohanSession),
            includeSoftDeleted = false
        )

        // Blank row & soft-deleted & alokkumar must be filtered out; biswo must sort first
        assertEquals(listOf("biswo", "meera_odisha", "rohan"), merged.map { it.accountKey })

        val resolvedBiswo = merged[0]
        assertEquals(AdminRole.SUPER_ADMIN.name, resolvedBiswo.role)
        assertEquals(PicnicFinancialMath.MASTER_SUPER_ADMIN_USERNAME, resolvedBiswo.username)
        assertTrue(resolvedBiswo.active)
        assertEquals("HASHED", resolvedBiswo.passwordHash)
        assertEquals("SALTED", resolvedBiswo.passwordSalt)
        assertEquals(AdminPermission.ALL_KEYS, resolvedBiswo.permissions)

        val resolvedMeera = merged[1]
        assertEquals(AdminRole.ADMIN.name, resolvedMeera.role)
        assertEquals("uid_meera", resolvedMeera.linkedUid)
        assertEquals("meera@example.com", resolvedMeera.email)

        val resolvedRohan = merged[2]
        assertEquals(AdminRole.ADMIN.name, resolvedRohan.role)
        assertEquals("uid_rohan", resolvedRohan.linkedUid)
        assertEquals("rohan", resolvedRohan.displayName)
        assertEquals("HASHED", resolvedRohan.passwordHash)
    }

    @Test
    fun whiteBox_adminModelAndRbac_verifiesPrivilegeBoundariesAndExpiry() {
        val standardAdmin = AdminSession(
            uid = "u_std",
            accountKey = "k_std",
            username = "std_admin",
            email = "std@example.com",
            role = AdminRole.ADMIN.name,
            permissions = listOf(AdminPermission.VIEW_PLANS.key, "non_existent_perm")
        )
        assertFalse(standardAdmin.isSuperAdmin)
        assertFalse(standardAdmin.isMainSuperAdmin)
        assertTrue(standardAdmin.hasPermission(AdminPermission.VIEW_PLANS))
        assertFalse(standardAdmin.hasPermission(AdminPermission.MANAGE_PAYMENTS))
        assertFalse(PicnicFinancialMath.canManageAdmins(standardAdmin, "u_std"))

        val staleSuperAdmin = AdminSession(
            uid = "other_uid",
            accountKey = "other_key",
            username = "other_admin",
            email = "other@example.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        assertFalse(PicnicFinancialMath.canManageAdmins(staleSuperAdmin, "biswo_uid"))
        assertTrue(PicnicFinancialMath.canManageAdmins(staleSuperAdmin, null))

        val biswoSession = AdminSession(
            uid = "biswo_uid",
            accountKey = "biswo",
            username = "biswo.py",
            email = "biswoprakash337@gmail.com",
            role = AdminRole.SUPER_ADMIN.name
        )
        assertTrue(PicnicFinancialMath.canManageAdmins(biswoSession, "different_uid"))
        assertTrue(PicnicFinancialMath.isLegacyExtraSuperAdmin("alok", "AlokKumar", "a@b.com", AdminRole.ADMIN.name))
        assertFalse(PicnicFinancialMath.isLegacyExtraSuperAdmin("biswo", "biswo.py", "biswoprakash337@gmail.com", AdminRole.SUPER_ADMIN.name))

        val expiredTempAccount = AdminAccount(
            mustChangePassword = true,
            tempPasswordExpiresAt = Timestamp(Date(System.currentTimeMillis() - 60_000L)),
            lockedUntil = Timestamp(Date(System.currentTimeMillis() + 60_000L))
        )
        assertTrue(expiredTempAccount.isTempPasswordExpired)
        assertTrue(expiredTempAccount.isLockedNow)
    }

    // =========================================================================
    // 3. FINANCIAL MATH & WORKSPACE AGGREGATION WHITE-BOX TESTS
    // =========================================================================

    @Test
    fun whiteBox_financialMathAndComputeWorkspaceState_verifyInvariantsAndBoundaries() {
        // Payment validation boundaries: NaN, Infinite, negative, 299.99, 300.00, exact, partial, extra
        assertTrue(PicnicFinancialMath.validatePaymentInput(Double.NaN, 500.0) is PaymentValidationResult.InvalidAmount)
        assertTrue(PicnicFinancialMath.validatePaymentInput(Double.POSITIVE_INFINITY, 500.0) is PaymentValidationResult.InvalidAmount)
        assertTrue(PicnicFinancialMath.validatePaymentInput(299.99, 500.0, "₹") is PaymentValidationResult.InvalidAmount)

        val partial = PicnicFinancialMath.validatePaymentInput(300.0, 500.0, "₹")
        assertTrue(partial is PaymentValidationResult.ValidPartial)
        assertEquals(200.0, (partial as PaymentValidationResult.ValidPartial).remainingAfter, 0.001)

        val exact = PicnicFinancialMath.validatePaymentInput(500.0, 500.0, "₹")
        assertTrue(exact is PaymentValidationResult.ValidExact)

        val extra = PicnicFinancialMath.validatePaymentInput(650.0, 500.0, "₹")
        assertTrue(extra is PaymentValidationResult.ValidExtra)
        assertEquals(150.0, (extra as PaymentValidationResult.ValidExtra).extraContribution, 0.001)

        // Edit & delete payment clamping ensures paid never goes negative
        val editedDown = PicnicFinancialMath.applyEditedPayment(
            payable = 500.0,
            currentPaid = 200.0,
            oldAmount = 350.0, // paidWithoutOld clamps to 0.0
            newAmount = 300.0,
            overpaymentAuthorized = false
        )
        assertEquals(300.0, editedDown.amountPaid, 0.001)
        assertEquals(200.0, editedDown.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PARTIAL, editedDown.paymentStatus)

        val deletedAll = PicnicFinancialMath.applyDeletedPayment(payable = 500.0, currentPaid = 300.0, deletedAmount = 450.0)
        assertEquals(0.0, deletedAll.amountPaid, 0.001)
        assertEquals(500.0, deletedAll.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PENDING, deletedAll.paymentStatus)

        // computeWorkspaceState excludes voided payments & inactive registrations, and computes negative remainingBalance cleanly
        val plan = PicnicPlan(id = "p1", name = "Konark Trip", status = PicnicStatus.UPCOMING.name)
        val p1 = Participant(id = "part1", fullName = "Asha")
        val p2 = Participant(id = "part2", fullName = "Bikash")
        val regs = listOf(
            PicnicParticipant(id = "r1", picnicPlanId = "p1", participantId = "part1", amountPayable = 500.0, amountPaid = 500.0, remainingBalance = 0.0, active = true),
            PicnicParticipant(id = "r2", picnicPlanId = "p1", participantId = "part2", amountPayable = 500.0, amountPaid = 0.0, remainingBalance = 500.0, active = false) // inactive!
        )
        val pays = listOf(
            Payment(id = "pay1", picnicPlanId = "p1", participantId = "part1", amount = 500.0, voided = false),
            Payment(id = "pay2", picnicPlanId = "p1", participantId = "part2", amount = 900.0, voided = true) // voided!
        )
        val exps = listOf(
            Expense(id = "e1", picnicPlanId = "p1", category = ExpenseCategory.TRANSPORTATION.name, amount = 750.0)
        )
        val state = computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Odisha Club"),
            plans = listOf(plan),
            participants = listOf(p1, p2),
            registrations = regs,
            payments = pays,
            expenses = exps,
            admins = listOf(AdminAccount(accountKey = "biswo", active = true), AdminAccount(accountKey = "off", active = false)),
            logs = listOf(ActivityLog(id = "l1", adminUsername = "biswo.py"))
        )

        assertEquals(500.0, state.dashboard.totalPayable, 0.001)
        assertEquals(500.0, state.dashboard.totalCollected, 0.001)
        assertEquals(0.0, state.dashboard.totalPending, 0.001)
        assertEquals(750.0, state.dashboard.totalExpenses, 0.001)
        assertEquals(-250.0, state.dashboard.remainingBalance, 0.001)
        assertEquals(1, state.dashboard.totalAdmins)
        assertEquals(1, state.dashboard.paidCount)
        assertEquals(1, state.dashboard.pendingCount) // p2 has no active registration
    }

    // =========================================================================
    // 4. UTILITIES WHITE-BOX TESTS (QR, InviteLink, ReportExporter, ErrorHandler)
    // =========================================================================

    @Test
    fun whiteBox_qrCodeGenerator_exercisesEmptyVersionBoundariesAndVersion7Plus() {
        assertNull(QrCodeGenerator.generate(""))
        // Exceeds Version 12 Level L byte capacity (~367 bytes) -> safely returns null
        assertNull(QrCodeGenerator.generate("X".repeat(500)))

        // Short URL -> Version 1..3
        val vSmall = QrCodeGenerator.generate("picnicplanner://invite?workspace=Odisha")
        assertNotNull(vSmall)
        assertTrue(vSmall!!.size in 21..33)
        // Finder pattern top-left dark pixel
        assertTrue(vSmall.modules[0][0])

        // Medium-long URL (~170 bytes) -> hits Version >= 7 BCH version-info & 3x3 alignment path
        val vLarge = QrCodeGenerator.generate("https://example.github.io/picnic/download.html?workspace=" + "Odisha".repeat(25))
        assertNotNull(vLarge)
        assertTrue(vLarge!!.size >= 45) // Version 7 is 45x45
        // Dark module at (n - 8, 8)
        assertTrue(vLarge.modules[vLarge.size - 8][8])
    }

    @Test
    fun whiteBox_inviteLinkHelper_exercisesSanitizationUrlBuildingAndDeepLinkParsing() {
        assertFalse(InviteLinkHelper.isConfiguredHostingUrl(""))
        assertFalse(InviteLinkHelper.isConfiguredHostingUrl(InviteLinkHelper.DEFAULT_GITHUB_PAGES_TEMPLATE))
        assertFalse(InviteLinkHelper.isConfiguredHostingUrl("https://YOUR_USERNAME.github.io/app"))
        assertTrue(InviteLinkHelper.isConfiguredHostingUrl("myuser.github.io/picnic/"))

        assertEquals("biswo.py_1", InviteLinkHelper.sanitizeUsername("  @biswo.py_1!#$  "))
        assertEquals(40, InviteLinkHelper.sanitizeUsername("a".repeat(60)).length)

        val deepLink = InviteLinkHelper.buildDeepLinkUri("Odisha Picnic & Camp", "@rahul", InviteMode.REQUEST_ACCESS)
        val parsed = InviteLinkHelper.parseInviteUriString(deepLink)
        assertNotNull(parsed)
        assertEquals("rahul", parsed!!.username)
        assertEquals("Odisha Picnic & Camp", parsed.workspaceName)
        assertEquals(InviteMode.REQUEST_ACCESS, parsed.mode)

        // Intent & invalid scheme/host guards
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink))
        assertEquals("rahul", InviteLinkHelper.parseDeepLinkIntent(intent)?.username)
        assertNull(InviteLinkHelper.parseDeepLinkIntent(Intent(Intent.ACTION_SEND, Uri.parse(deepLink))))
        assertNull(InviteLinkHelper.parseInviteUriString("https://evil.example.com/invite?username=x"))
        assertNull(InviteLinkHelper.parseInviteUriString("picnicplanner://invite"))

        val shareWithoutHost = InviteLinkHelper.buildInviteShareMessage(baseUrl = "", workspaceName = "Odisha Club", username = "")
        assertFalse(shareWithoutHost.contains("Direct APK Download"))
        assertTrue(shareWithoutHost.contains("picnicplanner://invite"))
    }

    @Test
    fun whiteBox_reportExporter_exercisesAll6ReportTypesXmlCsvEscapingAndPdfGeneration() {
        val trickyName = """Puri <Beach> & "Catering" '2026'"""
        val summaryPlan = PicnicPlan(id = "p1", name = trickyName, picnicDate = "2026-12-30", status = PicnicStatus.UPCOMING.name)
        val part = Participant(id = "pt1", fullName = trickyName, phone = "9876543210", registrationDate = "2026-12-01")
        val reg = PicnicParticipant(id = "r1", picnicPlanId = "p1", participantId = "pt1", amountPayable = 500.0, amountPaid = 300.0, remainingBalance = 200.0, paymentStatus = PaymentStatus.PARTIAL.name, active = true)
        val pay = Payment(id = "pm1", transactionCode = "TXN-1", picnicPlanId = "p1", participantId = "pt1", participantName = trickyName, picnicPlanName = trickyName, amount = 300.0, paymentDate = "2026-12-02", recordedByUsername = "biswo.py")
        val exp = Expense(id = "ex1", title = trickyName, category = ExpenseCategory.FOOD_AND_GROCERIES.name, amount = 250.0, expenseDate = "2026-12-03", picnicPlanId = "p1", picnicPlanName = trickyName, addedByUsername = "biswo.py")

        val planSummary = com.example.data.model.PlanFinancialSummary(summaryPlan, listOf(reg), listOf(pay), listOf(exp), 500.0, 300.0, 200.0, 250.0, 50.0)
        val partSummary = com.example.data.model.ParticipantSummary(part, listOf(reg), 500.0, 300.0, 200.0, PaymentStatus.PARTIAL)

        // All 6 ReportTypes execute cleanly on both populated & empty lists
        ReportType.entries.forEach { reportType ->
            val table = ReportExporter.buildReportTable(
                type = reportType,
                currency = "₹",
                workspaceName = "Odisha Club",
                picnicLabel = "All",
                dateRangeLabel = "2026",
                participants = listOf(partSummary),
                payments = listOf(pay),
                expenses = listOf(exp),
                planSummaries = listOf(planSummary)
            )
            assertTrue(table.headers.isNotEmpty())

            val csvOut = ByteArrayOutputStream()
            ReportExporter.writeCsv(table, csvOut)
            assertTrue(csvOut.toString(Charsets.UTF_8.name()).contains("Odisha Club"))

            val xlsxOut = ByteArrayOutputStream()
            ReportExporter.writeXlsx(table, xlsxOut)
            val entries = mutableMapOf<String, String>()
            ZipInputStream(ByteArrayInputStream(xlsxOut.toByteArray())).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    entries[e.name] = zis.bufferedReader().readText()
                    e = zis.nextEntry
                }
            }
            val sheetXml = entries["xl/worksheets/sheet1.xml"].orEmpty()
            assertFalse("Raw unescaped & must not exist in XLSX XML", sheetXml.contains(" & "))
            if (table.rows.isNotEmpty()) {
                assertTrue(sheetXml.contains("&lt;Beach&gt;") || sheetXml.contains("&amp;"))
            }

            val emptyTable = ReportExporter.buildReportTable(reportType, "₹", "Empty", "None", "All", emptyList(), emptyList(), emptyList(), emptyList())
            val emptyCsvOut = ByteArrayOutputStream()
            ReportExporter.writeCsv(emptyTable, emptyCsvOut)
            assertTrue(emptyCsvOut.toString(Charsets.UTF_8.name()).contains("Empty"))
        }

        // Test > 26 columns XLSX columnRef (AA, AB) and multi-page PDF pagination
        val wideHeaders = (1..28).map { "Col$it" }
        val manyRows = (1..40).map { r -> (1..28).map { c -> "R${r}C$c" } }
        val wideTable = com.example.util.ReportTable("Wide", "Sub", wideHeaders, manyRows, listOf("Total" to "40"))
        val wideXlsx = ByteArrayOutputStream()
        ReportExporter.writeXlsx(wideTable, wideXlsx)
        var wideSheet = ""
        ZipInputStream(ByteArrayInputStream(wideXlsx.toByteArray())).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                if (e.name == "xl/worksheets/sheet1.xml") wideSheet = zis.bufferedReader().readText()
                e = zis.nextEntry
            }
        }
        assertTrue(wideSheet.contains("""r="AA4""""))
        assertTrue(wideSheet.contains("""r="AB4""""))

        try {
            val multiPagePdf = ByteArrayOutputStream()
            ReportExporter.writePdf(wideTable, multiPagePdf)
            assertTrue(multiPagePdf.toByteArray().size > 1000)

            val receiptPdf = ByteArrayOutputStream()
            ReportExporter.writeReceiptPdf(pay, "Odisha Club", "₹", receiptPdf)
            assertTrue(receiptPdf.toByteArray().isNotEmpty())
        } catch (e: IllegalStateException) {
            // Robolectric 4.16.1 SDK 36 host JVM does not bind native Skia PdfDocument JNI
            assertEquals("document is closed!", e.message)
        }

        val context = RuntimeEnvironment.getApplication()
        clearFileProviderCacheForTest()
        val exportUri = ReportExporter.createShareableCacheFile(context, "wb_export.xlsx") { os ->
            ReportExporter.writeXlsx(wideTable, os)
        }
        assertEquals("content", exportUri.scheme)
        clearFileProviderCacheForTest()
    }

    private fun clearFileProviderCacheForTest() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            @Suppress("UNCHECKED_CAST")
            val map = field.get(null) as? MutableMap<*, *>
            map?.clear()
        }
    }

    @Test
    fun whiteBox_firestoreErrorHandler_unwrapsCauseChainAndSerializesOperation() {
        val nested = IllegalStateException("wrapper", IllegalArgumentException("PERMISSION_DENIED: invalid claim"))
        val jsonStr = handleFirestoreError(nested, OperationType.UPDATE, "admin_accounts/test")
        val obj = JSONObject(jsonStr)
        assertEquals("wrapper", obj.getString("error"))
        assertEquals("update", obj.getString("operationType"))
        assertEquals("admin_accounts/test", obj.getString("path"))
        assertTrue(obj.has("authInfo"))
    }

    // =========================================================================
    // 5. STATIC WHITE-BOX AUDIT OF FIRESTORE SECURITY RULES INVARIANTS
    // =========================================================================

    @Test
    fun whiteBox_firestoreRules_enforceZeroTrustCaseInsensitiveEmailAndFinancialGuards() {
        val rulesFile = listOf(
            File("firestore.rules"),
            File("../firestore.rules")
        ).firstOrNull { it.exists() }
        assertNotNull("firestore.rules must exist in project root", rulesFile)
        val rules = rulesFile!!.readText()

        assertTrue(rules.contains("allow read, write: if false;")) // default deny
        assertTrue(rules.contains("request.auth.token.email.lower()")) // case-insensitive Google email match
        assertTrue(rules.contains("existing().email.lower() == request.auth.token.email.lower()"))
        assertTrue(rules.contains("incoming().amount >= 300")) // server-side min payment rule
        assertTrue(rules.contains("allow update, delete: if false;")) // immutable activity_logs
        assertTrue(rules.contains("!isBiswoAccount(existing())")) // biswo anti-tamper guard
        assertTrue(rules.contains("match /settings/trusted_device")) // hardware device lock collection
    }

    // =========================================================================
    // 6. ODISHA MAP ENGINE, BOUNDARY MATH & COMPOSE UI WHITE-BOX TESTS
    // =========================================================================

    @Test
    fun whiteBox_odishaMapEngine_exercisesBoundaryMathPreferencesAndUiRendering() {
        // Degenerate zero-length segment in pointToSegmentDistanceMeters
        val pt = GeoPoint(20.2961, 85.8245)
        assertEquals(0.0, NavigationMath.pointToSegmentDistanceMeters(pt, pt, pt), 0.1)

        // NaN / negative formatters & negative tileX wrapping
        assertEquals("0 m", NavigationMath.formatDistance(Double.NaN))
        assertEquals("0 m", NavigationMath.formatDistance(-10.0))
        assertEquals("1 min", NavigationMath.formatDuration(-5.0))
        assertEquals(7, NavigationMath.clampTileX(-1, 3))
        assertEquals(0, NavigationMath.clampTileX(8, 3))

        // MapPreferencesStore persistence, deduplication within 40m, and removal
        val ctx = RuntimeEnvironment.getApplication()
        val prefs = ctx.getSharedPreferences("wb_map_prefs", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        val store = MapPreferencesStore(prefs)
        assertEquals(MapLayer.STANDARD, store.loadLayer())
        store.saveLayer(MapLayer.TOPO)
        assertEquals(MapLayer.TOPO, store.loadLayer())

        val afterAdd = store.toggleSavedPlace("Puri Beach", "Puri, Odisha", GeoPoint(19.7983, 85.8249), "beach")
        assertEquals(1, afterAdd.size)
        // Nearby toggle (<40m) removes duplicate
        val afterToggleOff = store.toggleSavedPlace("Duplicate", "Puri", GeoPoint(19.79835, 85.82495), "beach")
        assertEquals(0, afterToggleOff.size)

        store.recordRecentSearch("Chilika", "Chilika Lake", GeoPoint(19.7267, 85.1765), "lake")
        val secondSearch = store.recordRecentSearch("Chilika", "Chilika Lake", GeoPoint(19.7267, 85.1765), "lake")
        assertEquals(2, secondSearch.first().count)

        // Verify Odisha Directory has featured quick chips and all coordinates sit strictly inside Odisha
        assertTrue(OdishaPlacesDirectory.featuredQuickSpots.size >= 6)
        OdishaPlacesDirectory.allPlaces.forEach { place ->
            assertTrue("${place.name} must be in Odisha bounds", NavigationMath.isPointInOdishaBounds(place.point))
            assertTrue(OdishaPlacesDirectory.isOdishaLocation(place.point.lat, place.point.lon, "Odisha", place.formattedDisplayName))
        }

        // Render NavigationMapScreen under Robolectric Compose to verify Odisha-only badge, quick spots & scale bar
        val dummyState = computeWorkspaceState(
            settings = SharedAuthSettings(workspaceName = "Odisha Picnics", currencySymbol = "₹"),
            plans = listOf(PicnicPlan(id = "od1", name = "Winter Konark", destination = "Konark Sun Temple", startingLocation = "Bhubaneswar")),
            participants = emptyList(),
            registrations = emptyList(),
            payments = emptyList(),
            expenses = emptyList(),
            admins = emptyList(),
            logs = emptyList()
        )
        composeRule.setContent {
            PicnicPlannerTheme(appTheme = AppTheme.FOREST) {
                NavigationMapScreen(data = dummyState)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("navigation_map_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("odisha_only_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Odisha Only").assertIsDisplayed()
        composeRule.onNodeWithTag("odisha_quick_spots_row").assertIsDisplayed()
        composeRule.onNodeWithTag("navigation_map_screen").performScrollToNode(hasTestTag("map_scale_badge"))
        composeRule.onNodeWithTag("map_scale_badge").assertIsDisplayed()
    }
}
