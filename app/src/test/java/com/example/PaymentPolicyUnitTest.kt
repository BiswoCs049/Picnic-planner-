package com.example

import com.example.data.model.Payment
import com.example.data.model.PaymentStatus
import com.example.data.model.PaymentValidationResult
import com.example.data.model.PicnicFinancialMath
import com.example.data.model.PicnicPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentPolicyUnitTest {

    @Test
    fun `quickPaymentOptions includes minimum 300 and default 500 in ascending order`() {
        val options = PicnicFinancialMath.quickPaymentOptions()
        assertTrue(options.contains(PicnicFinancialMath.MIN_PAYMENT_AMOUNT.toInt()))
        assertTrue(options.contains(PicnicFinancialMath.DEFAULT_CONTRIBUTION_AMOUNT.toInt()))
        assertEquals(options.sorted(), options)
        assertEquals(500.0, PicnicPlan().perPersonContribution, 0.001)
    }

    @Test
    fun `formatCompactAmount formats whole numbers without trailing decimals and keeps cents`() {
        assertEquals("300", PicnicFinancialMath.formatCompactAmount(300.0))
        assertEquals("500", PicnicFinancialMath.formatCompactAmount(500.00))
        assertEquals("425.50", PicnicFinancialMath.formatCompactAmount(425.5))
        assertEquals("1234.57", PicnicFinancialMath.formatCompactAmount(1234.567))
    }

    @Test
    fun `validatePaymentInput rejects invalid NaN zero negative and below minimum with exact shortfall`() {
        val nanResult = PicnicFinancialMath.validatePaymentInput(Double.NaN, 500.0, "₹")
        assertTrue(nanResult is PaymentValidationResult.InvalidAmount)
        assertFalse(nanResult.isValid)
        assertTrue(nanResult.message.contains("₹300"))
        assertTrue(nanResult.message.contains("₹500"))

        val infResult = PicnicFinancialMath.validatePaymentInput(Double.POSITIVE_INFINITY, 500.0, "₹")
        assertTrue(infResult is PaymentValidationResult.InvalidAmount)
        assertFalse(infResult.isValid)

        val zeroResult = PicnicFinancialMath.validatePaymentInput(0.0, 500.0, "$")
        assertTrue(zeroResult is PaymentValidationResult.InvalidAmount)
        assertEquals(300.0, (zeroResult as PaymentValidationResult.InvalidAmount).shortfallToMin, 0.001)

        val negResult = PicnicFinancialMath.validatePaymentInput(-50.0, 500.0, "$")
        assertTrue(negResult is PaymentValidationResult.InvalidAmount)

        val lowResult = PicnicFinancialMath.validatePaymentInput(250.0, 500.0, "₹")
        assertTrue(lowResult is PaymentValidationResult.InvalidAmount)
        assertEquals(50.0, (lowResult as PaymentValidationResult.InvalidAmount).shortfallToMin, 0.001)
        assertTrue(lowResult.message.contains("₹50"))

        val justUnderResult = PicnicFinancialMath.validatePaymentInput(299.99, 500.0, "₹")
        assertTrue(justUnderResult is PaymentValidationResult.InvalidAmount)
        assertEquals(0.01, (justUnderResult as PaymentValidationResult.InvalidAmount).shortfallToMin, 0.001)
    }

    @Test
    fun `validatePaymentInput classifies partial exact and extra payments accurately`() {
        val partial = PicnicFinancialMath.validatePaymentInput(300.0, 500.0, "₹")
        assertTrue(partial is PaymentValidationResult.ValidPartial)
        assertTrue(partial.isValid)
        assertEquals(200.0, (partial as PaymentValidationResult.ValidPartial).remainingAfter, 0.001)
        assertTrue(partial.message.contains("₹200"))

        val exact = PicnicFinancialMath.validatePaymentInput(500.0, 500.0, "₹")
        assertTrue(exact is PaymentValidationResult.ValidExact)
        assertTrue(exact.isValid)
        assertTrue(exact.message.contains("₹500"))

        val extra = PicnicFinancialMath.validatePaymentInput(1200.0, 500.0, "₹")
        assertTrue(extra is PaymentValidationResult.ValidExtra)
        assertTrue(extra.isValid)
        assertEquals(700.0, (extra as PaymentValidationResult.ValidExtra).extraContribution, 0.001)
        assertTrue(extra.message.contains("+₹700"))

        val alreadySettledExtra = PicnicFinancialMath.validatePaymentInput(300.0, 0.0, "$")
        assertTrue(alreadySettledExtra is PaymentValidationResult.ValidExtra)
        assertEquals(300.0, (alreadySettledExtra as PaymentValidationResult.ValidExtra).extraContribution, 0.001)
    }

    @Test
    fun `validatePaymentAmount throws clear shortfall error on invalid values and rounds cents`() {
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.validatePaymentAmount(Double.NaN)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.validatePaymentAmount(Double.NEGATIVE_INFINITY)
        }
        val lowEx = assertThrows(IllegalArgumentException::class.java) {
            PicnicFinancialMath.validatePaymentAmount(220.0)
        }
        assertTrue(lowEx.message.orEmpty().contains("add 80"))
        assertTrue(lowEx.message.orEmpty().contains("300"))
        assertTrue(lowEx.message.orEmpty().contains("500"))

        assertEquals(300.0, PicnicFinancialMath.validatePaymentAmount(300.0), 0.001)
        assertEquals(450.56, PicnicFinancialMath.validatePaymentAmount(450.556), 0.001)
        assertEquals(10000.0, PicnicFinancialMath.validatePaymentAmount(10000.0), 0.001)
    }

    @Test
    fun `computeExtraContribution handles zero negative NaN and surplus balances`() {
        assertEquals(0.0, PicnicFinancialMath.computeExtraContribution(500.0, 300.0), 0.001)
        assertEquals(0.0, PicnicFinancialMath.computeExtraContribution(500.0, 500.0), 0.001)
        assertEquals(250.0, PicnicFinancialMath.computeExtraContribution(500.0, 750.0), 0.001)
        assertEquals(300.0, PicnicFinancialMath.computeExtraContribution(-10.0, 300.0), 0.001)
        assertEquals(0.0, PicnicFinancialMath.computeExtraContribution(500.0, Double.NaN), 0.001)
    }

    @Test
    fun `computeCollectionSummary ignores voided entries and aggregates stats accurately`() {
        val emptySummary = PicnicFinancialMath.computeCollectionSummary(emptyList())
        assertEquals(0, emptySummary.count)
        assertEquals(0.0, emptySummary.totalCollected, 0.001)
        assertEquals(0.0, emptySummary.averageAmount, 0.001)

        val payments = listOf(
            Payment(id = "p1", amount = 300.0, voided = false, overpaymentAuthorized = false),
            Payment(id = "p2", amount = 500.0, voided = false, overpaymentAuthorized = false),
            Payment(id = "p3", amount = 1000.0, voided = false, overpaymentAuthorized = true),
            Payment(id = "p_void", amount = 9999.0, voided = true, overpaymentAuthorized = true),
            Payment(id = "p_zero", amount = 0.0, voided = false, overpaymentAuthorized = false)
        )
        val summary = PicnicFinancialMath.computeCollectionSummary(payments)
        assertEquals(3, summary.count)
        assertEquals(1800.0, summary.totalCollected, 0.001)
        assertEquals(600.0, summary.averageAmount, 0.001)
        assertEquals(300.0, summary.minAmount, 0.001)
        assertEquals(1000.0, summary.maxAmount, 0.001)
        assertEquals(1, summary.extraCount)
    }

    @Test
    fun `buildPaymentFeedbackMessage returns clear response for partial paid and extra`() {
        val partialMsg = PicnicFinancialMath.buildPaymentFeedbackMessage("₹", "Aarav", 300.0, 200.0, 0.0)
        assertEquals("Recorded ₹300 for Aarav — ₹200 remaining.", partialMsg)

        val paidMsg = PicnicFinancialMath.buildPaymentFeedbackMessage("₹", "Priya", 500.0, 0.0, 0.0)
        assertEquals("Recorded ₹500 for Priya — balance is now fully paid.", paidMsg)

        val extraMsg = PicnicFinancialMath.buildPaymentFeedbackMessage("₹", "Rohan", 850.0, 0.0, 350.0)
        assertEquals("Recorded ₹850 for Rohan (includes +₹350 extra contribution).", extraMsg)
    }

    @Test
    fun `applyNewPayment supports high contribution without cap and marks PAID`() {
        val result = PicnicFinancialMath.applyNewPayment(
            payable = 500.0,
            currentPaid = 0.0,
            paymentAmount = 5000.0,
            overpaymentAuthorized = false
        )
        assertEquals(5000.0, result.amountPaid, 0.001)
        assertEquals(0.0, result.remainingBalance, 0.001)
        assertEquals(PaymentStatus.PAID, result.paymentStatus)
    }
}
