package com.anhvu.loanpay.featurekit.preview

import com.anhvu.loanpay.domain.model.Installment
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.money.Money
import java.time.LocalDate
import java.util.Currency

/**
 * ARCH: fixtures for @Preview composables ONLY — :feature-kit must stay free
 * of :data so previews never drag the fake backend (and its Hilt graph) into
 * the design system. Screen-level preview data lives per feature in
 * @PreviewParameter providers; these are just enough to render a component.
 */
object PreviewFixtures {
    val usd: Currency = Currency.getInstance("USD")

    val activeLoan: Loan =
        Loan(
            id = LoanId("loan-001"),
            customerName = "Amara Okafor",
            deviceModel = "Samsung Galaxy A15",
            deviceImageUrl = null,
            principal = Money.of("299.99", usd),
            outstanding = Money.of("149.99", usd),
            status = LoanStatus.ACTIVE,
            startDate = LocalDate.of(2026, 1, 15),
            installments =
                listOf(
                    Installment(
                        1,
                        LocalDate.of(2026, 2, 15),
                        Money.of("50.00", usd),
                        InstallmentStatus.PAID,
                        LocalDate.of(2026, 2, 14),
                    ),
                    Installment(
                        2,
                        LocalDate.of(2026, 3, 15),
                        Money.of("50.00", usd),
                        InstallmentStatus.PAID,
                        LocalDate.of(2026, 3, 15),
                    ),
                    Installment(
                        3,
                        LocalDate.of(2026, 4, 15),
                        Money.of("49.99", usd),
                        InstallmentStatus.PAID,
                        LocalDate.of(2026, 4, 12),
                    ),
                    Installment(4, LocalDate.of(2026, 5, 15), Money.of("50.00", usd), InstallmentStatus.DUE, null),
                    Installment(5, LocalDate.of(2026, 6, 15), Money.of("50.00", usd), InstallmentStatus.UPCOMING, null),
                    Installment(6, LocalDate.of(2026, 7, 15), Money.of("50.00", usd), InstallmentStatus.UPCOMING, null),
                ),
        )

    val overdueLoan: Loan =
        activeLoan.copy(
            id = LoanId("loan-002"),
            customerName = "Binh Tran",
            deviceModel = "Xiaomi Redmi Note 13",
            status = LoanStatus.OVERDUE,
            installments =
                activeLoan.installments.map {
                    if (it.status == InstallmentStatus.DUE) it.copy(status = InstallmentStatus.OVERDUE) else it
                },
        )
}
