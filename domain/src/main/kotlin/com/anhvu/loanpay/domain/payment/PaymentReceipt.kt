package com.anhvu.loanpay.domain.payment

import com.anhvu.loanpay.domain.money.Money
import java.time.Instant

data class PaymentReceipt(
    val receiptId: String,
    val amount: Money,
    val paidAt: Instant,
)
