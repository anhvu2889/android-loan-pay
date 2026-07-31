package com.anhvu.loanpay.domain.repository

import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.money.Money
import com.anhvu.loanpay.domain.payment.PaymentReceipt
import com.anhvu.loanpay.domain.payment.PaymentRequest

interface PaymentRepository {
    suspend fun paymentMethods(): List<PaymentMethod>

    suspend fun feeQuote(
        loanId: LoanId,
        amount: Money,
    ): Money

    /**
     * FINTECH: submit is NEVER retried automatically. On any failure — even a
     * retryable transport error — the outcome is unknown to the client (a
     * timeout may have landed server-side). Only a human decision retries,
     * and only with the byte-identical idempotency key from [request].
     */
    suspend fun submit(request: PaymentRequest): PaymentReceipt
}
