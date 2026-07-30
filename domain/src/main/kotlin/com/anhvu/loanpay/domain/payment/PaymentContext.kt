package com.anhvu.loanpay.domain.payment

import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.money.Money

/**
 * Everything the payment screen needs before the user may pay. Loaded as one
 * unit — loan, methods and fee load in parallel and FAIL TOGETHER, because a
 * payment screen with a loan but no fee quote is not a degraded experience,
 * it is a wrong one.
 */
data class PaymentContext(
    val loan: Loan,
    val methods: List<PaymentMethod>,
    val fee: Money,
) {
    val amountDue: Money = requireNotNull(loan.nextDue) { "Payment context requires a payable installment" }.amount

    val total: Money = amountDue + fee
}
