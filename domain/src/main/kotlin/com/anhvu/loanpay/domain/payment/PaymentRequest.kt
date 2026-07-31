package com.anhvu.loanpay.domain.payment

import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money

data class PaymentRequest(
    val loanId: LoanId,
    val methodId: PaymentMethodId,
    val amount: Money,
    val idempotencyKey: IdempotencyKey,
)
