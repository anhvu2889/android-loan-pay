package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSeedTest {
    @Test
    fun `every schedule allocates the principal penny-exactly`() {
        // FINTECH: sum of installments == principal, to the cent, for every
        // loan — "divide and round each" would create or destroy money.
        FakeSeed.loans.forEach { loan ->
            val allocated =
                loan.installments.fold(Money.zero(FakeSeed.currency)) { acc, installment ->
                    acc + installment.amount
                }
            assertEquals("loan ${loan.id.value}", loan.principal, allocated)
        }
    }

    @Test
    fun `outstanding equals the unpaid remainder`() {
        FakeSeed.loans.forEach { loan ->
            val unpaid =
                loan.installments
                    .filter { it.status != InstallmentStatus.PAID }
                    .fold(Money.zero(FakeSeed.currency)) { acc, installment -> acc + installment.amount }
            assertEquals("loan ${loan.id.value}", unpaid, loan.outstanding)
        }
    }

    @Test
    fun `statuses are internally consistent`() {
        FakeSeed.loans.forEach { loan ->
            when (loan.status) {
                LoanStatus.PAID_OFF -> {
                    assertTrue(loan.installments.all { it.status == InstallmentStatus.PAID })
                    assertTrue(loan.outstanding.isZero)
                }
                LoanStatus.OVERDUE, LoanStatus.DEFAULTED ->
                    assertTrue(loan.installments.any { it.status == InstallmentStatus.OVERDUE })
                LoanStatus.ACTIVE -> {
                    assertTrue(loan.installments.none { it.status == InstallmentStatus.OVERDUE })
                    assertTrue(loan.outstanding.isPositive)
                }
            }
        }
    }

    @Test
    fun `the book spans more than three pages of unique loans`() {
        assertEquals(45, FakeSeed.loans.size)
        assertEquals(
            45,
            FakeSeed.loans
                .map { it.id }
                .distinct()
                .size,
        )
        assertTrue(LoanStatus.entries.all { status -> FakeSeed.loans.any { it.status == status } })
    }
}
