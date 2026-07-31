package com.anhvu.loanpay.domain.model

import com.anhvu.loanpay.domain.money.Money

/**
 * A draft application for a new device loan, as entered in the form.
 * FINTECH: fullName and nationalId are PII; this type must never be logged
 * or serialized outside the submission call.
 */
data class LoanApplication(
    val fullName: String,
    val nationalId: String,
    val phoneNumber: String,
    val deviceModel: String,
    val requestedAmount: Money,
    val termMonths: Int,
)
