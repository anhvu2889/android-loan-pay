package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.payment.PaymentReceipt
import com.anhvu.loanpay.domain.payment.PaymentRequest
import com.anhvu.loanpay.domain.repository.PaymentRepository
import com.anhvu.loanpay.domain.time.AppClock
import java.math.BigDecimal
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FakePaymentRepository
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : PaymentRepository {
        /**
         * FINTECH: the fake honors idempotency the way a correct server would —
         * a resubmitted key returns the ORIGINAL receipt instead of charging
         * again. This is what makes "retry reuses the byte-identical key"
         * testable end-to-end against the fake.
         */
        private val receiptsByKey = mutableMapOf<String, PaymentReceipt>()

        override suspend fun paymentMethods(): List<PaymentMethod> =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.PAYMENT_METHODS) { FakeSeed.paymentMethods }
            }

        override suspend fun feeQuote(
            loanId: LoanId,
            amount: Money,
        ): Money =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.FEE_QUOTE) {
                    // 1% processing fee, floored at $0.50 — BigDecimal end to end.
                    val onePercent = Money.of(amount.amount.multiply(BigDecimal("0.01")), amount.currency)
                    val floor = Money.of(BigDecimal("0.50"), amount.currency)
                    maxOf(onePercent, floor)
                }
            }

        override suspend fun submit(request: PaymentRequest): PaymentReceipt =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.SUBMIT_PAYMENT) {
                    receiptsByKey.getOrPut(request.idempotencyKey.value) {
                        PaymentReceipt(
                            receiptId = "rcpt-${request.idempotencyKey.value.takeLast(RECEIPT_SUFFIX_LENGTH)}",
                            amount = request.amount,
                            paidAt = clock.now(),
                        )
                    }
                }
            }

        private companion object {
            const val RECEIPT_SUFFIX_LENGTH = 8
        }
    }
