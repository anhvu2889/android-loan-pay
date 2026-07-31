package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.payment.IdempotencyKey
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant
import java.util.Currency

class FakePaymentRepositoryTest {
    private val usd = Currency.getInstance("USD")
    private val config = FakeBackendConfig()
    private val fixedClock = AppClock { Instant.parse("2026-07-01T10:00:00Z") }
    private val repository = FakePaymentRepository(FakeGateway(config), ErrorMapper(), fixedClock)

    private fun request(key: String) =
        PaymentRequest(
            loanId = LoanId("loan-001"),
            methodId = PaymentMethodId("pm-1"),
            amount = Money.of("50.00", usd),
            idempotencyKey = IdempotencyKey(key),
        )

    @Test
    fun `same idempotency key returns the original receipt`() =
        runTest {
            // FINTECH: the fake behaves like a correct server — a resubmitted
            // key is recognized, not re-charged.
            val first = repository.submit(request(key = "key-abc"))
            val replay = repository.submit(request(key = "key-abc"))

            assertEquals(first.receiptId, replay.receiptId)
        }

    @Test
    fun `different keys are different payments`() =
        runTest {
            val first = repository.submit(request(key = "key-one"))
            val second = repository.submit(request(key = "key-two"))

            assertNotEquals(first.receiptId, second.receiptId)
        }

    @Test
    fun `fee is one percent with a fifty cent floor`() =
        runTest {
            assertEquals(
                Money.of("5.00", usd),
                repository.feeQuote(LoanId("loan-001"), Money.of("500.00", usd)),
            )
            assertEquals(
                Money.of("0.50", usd),
                repository.feeQuote(LoanId("loan-001"), Money.of("10.00", usd)),
            )
        }
}
