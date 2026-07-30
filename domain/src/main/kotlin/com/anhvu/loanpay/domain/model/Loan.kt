package com.anhvu.loanpay.domain.model

import com.anhvu.loanpay.domain.money.Money
import java.time.LocalDate

/**
 * A phone-installment loan. The device itself is the collateral, which is why
 * the device model is first-class here and not display trivia.
 *
 * FINTECH: customerName is PII — it must never appear in logs, analytics
 * events, or error payloads. The logging layer enforces this by rule, this
 * comment is the contract.
 */
data class Loan(
    val id: LoanId,
    val customerName: String,
    val deviceModel: String,
    val deviceImageUrl: String?,
    val principal: Money,
    val outstanding: Money,
    val status: LoanStatus,
    val startDate: LocalDate,
    val installments: List<Installment>,
) {
    val nextDue: Installment? =
        installments.firstOrNull { it.status == InstallmentStatus.DUE || it.status == InstallmentStatus.OVERDUE }
            ?: installments.firstOrNull { it.status == InstallmentStatus.UPCOMING }
}
