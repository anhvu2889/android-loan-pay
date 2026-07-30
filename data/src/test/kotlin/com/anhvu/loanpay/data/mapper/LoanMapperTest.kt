package com.anhvu.loanpay.data.mapper

import com.anhvu.loanpay.data.dto.InstallmentDto
import com.anhvu.loanpay.data.dto.LoanDto
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDate
import java.util.Currency

class LoanMapperTest {
    private val usd = Currency.getInstance("USD")

    private val validDto =
        LoanDto(
            id = "loan-001",
            customerName = "Amara Okafor",
            deviceModel = "Samsung Galaxy A15",
            deviceImageUrl = null,
            currency = "USD",
            principal = "299.99",
            outstanding = "150.00",
            status = "ACTIVE",
            startDate = "2026-01-15",
            installments =
                listOf(
                    InstallmentDto(
                        index = 1,
                        dueDate = "2026-02-15",
                        amount = "50.00",
                        status = "PAID",
                        paidOn = "2026-02-14",
                    ),
                ),
        )

    @Test
    fun `maps a valid dto`() {
        val loan = validDto.toDomain()

        assertEquals("loan-001", loan.id.value)
        assertEquals(Money.of("299.99", usd), loan.principal)
        assertEquals(LoanStatus.ACTIVE, loan.status)
        assertEquals(LocalDate.of(2026, 1, 15), loan.startDate)
        assertEquals(InstallmentStatus.PAID, loan.installments.single().status)
    }

    @Test
    fun `unparseable money reports the failing key path`() {
        val bad = validDto.copy(principal = "29,999")

        val error =
            assertThrows(DomainError.InvalidData::class.java) {
                bad.toDomain()
            }
        assertEquals("loan.principal", error.keyPath)
    }

    @Test
    fun `unknown status reports the failing key path`() {
        val bad = validDto.copy(status = "FROZEN")

        val error =
            assertThrows(DomainError.InvalidData::class.java) {
                bad.toDomain()
            }
        assertEquals("loan.status", error.keyPath)
    }

    @Test
    fun `bad date reports the failing key path`() {
        val bad = validDto.copy(startDate = "15/01/2026")

        val error =
            assertThrows(DomainError.InvalidData::class.java) {
                bad.toDomain()
            }
        assertEquals("loan.startDate", error.keyPath)
    }

    @Test
    fun `bad currency reports the failing key path`() {
        val bad = validDto.copy(currency = "US DOLLARS")

        val error =
            assertThrows(DomainError.InvalidData::class.java) {
                bad.toDomain()
            }
        assertEquals("loan.currency", error.keyPath)
    }

    @Test
    fun `installment errors carry their index in the key path`() {
        val bad =
            validDto.copy(
                installments =
                    listOf(
                        InstallmentDto(index = 3, dueDate = "2026-04-15", amount = "not-money", status = "DUE"),
                    ),
            )

        val error =
            assertThrows(DomainError.InvalidData::class.java) {
                bad.toDomain()
            }
        assertEquals("installment[3].amount", error.keyPath)
    }
}
