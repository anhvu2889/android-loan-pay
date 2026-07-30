package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.domain.model.Installment
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Currency

/**
 * A deterministic 45-loan book — three-plus pages at the default page size,
 * every status represented, identical on every run so demos, screenshots and
 * tests all see the same world. Deliberately no Random: determinism by
 * construction beats determinism by seed discipline.
 */
@Suppress("MagicNumber")
object FakeSeed {
    val currency: Currency = Currency.getInstance("USD")

    /** Fixed "today" for the fake world, so statuses never drift with the wall clock. */
    val today: LocalDate = LocalDate.of(2026, 7, 1)

    private val deviceModels =
        listOf(
            "Samsung Galaxy A15",
            "Xiaomi Redmi Note 13",
            "Tecno Spark 20",
            "Infinix Hot 40",
            "Samsung Galaxy A25",
            "Oppo A38",
            "Vivo Y27",
            "Realme C67",
            "Nokia G42",
            "Motorola Moto G54",
            "Itel P55",
            "Honor X7b",
        )

    private val customerNames =
        listOf(
            "Amara Okafor",
            "Binh Tran",
            "Carlos Mendoza",
            "Divya Sharma",
            "Emeka Eze",
            "Fatima Diallo",
            "Huong Nguyen",
            "Ibrahim Sow",
            "Joko Widodo",
            "Kofi Mensah",
            "Linh Pham",
            "Maria Santos",
            "Nadia Haddad",
            "Omar Farouk",
            "Priya Patel",
        )

    val loans: List<Loan> = (0 until 45).map { buildLoan(it) }

    val paymentMethods: List<PaymentMethod> =
        listOf(
            PaymentMethod(PaymentMethodId("pm-1"), "Visa card", PaymentMethod.Kind.CARD, "4242"),
            PaymentMethod(PaymentMethodId("pm-2"), "Bank transfer", PaymentMethod.Kind.BANK_ACCOUNT, "8801"),
            PaymentMethod(PaymentMethodId("pm-3"), "Mobile wallet", PaymentMethod.Kind.MOBILE_WALLET, null),
        )

    fun loan(id: LoanId): Loan? = loans.firstOrNull { it.id == id }

    private fun buildLoan(index: Int): Loan {
        val termMonths = listOf(6, 9, 12)[index % 3]
        val principal = Money.of(BigDecimal(120 + index * 37).setScale(2), currency)
        val startDate = today.minusMonths((index % 14).toLong()).withDayOfMonth(1 + (index % 27))
        val status =
            when {
                index % 7 == 3 -> LoanStatus.PAID_OFF
                index % 11 == 5 -> LoanStatus.DEFAULTED
                index % 5 == 2 -> LoanStatus.OVERDUE
                else -> LoanStatus.ACTIVE
            }
        val installments = buildInstallments(principal, termMonths, startDate, status)
        val outstanding =
            installments
                .filter { it.status != InstallmentStatus.PAID }
                .fold(Money.zero(currency)) { acc, installment -> acc + installment.amount }
        return Loan(
            id = LoanId("loan-%03d".format(index + 1)),
            customerName = customerNames[index % customerNames.size],
            deviceModel = deviceModels[index % deviceModels.size],
            deviceImageUrl = "https://picsum.photos/seed/loan${index + 1}/200/200",
            principal = principal,
            outstanding = outstanding,
            status = status,
            startDate = startDate,
            installments = installments,
        )
    }

    /**
     * FINTECH: penny-exact allocation. principal / term rounded DOWN per
     * installment, with the remainder folded into the last one — the sum of
     * installments must equal the principal to the cent. "Divide and round
     * each" would silently create or destroy money.
     */
    private fun buildInstallments(
        principal: Money,
        termMonths: Int,
        startDate: LocalDate,
        loanStatus: LoanStatus,
    ): List<Installment> {
        val base =
            principal.amount
                .divide(BigDecimal(termMonths), 2, RoundingMode.DOWN)
        val remainder = principal.amount - base.multiply(BigDecimal(termMonths))
        val schedule =
            (1..termMonths).map { month ->
                val dueDate = startDate.plusMonths(month.toLong())
                val amount =
                    if (month == termMonths) {
                        Money.of(base + remainder, principal.currency)
                    } else {
                        Money.of(base, principal.currency)
                    }
                val status = installmentStatus(dueDate, loanStatus, isLast = month == termMonths)
                Installment(
                    index = month,
                    dueDate = dueDate,
                    amount = amount,
                    status = status,
                    paidOn = if (status == InstallmentStatus.PAID) dueDate.minusDays(1) else null,
                )
            }
        // An OVERDUE/DEFAULTED loan whose schedule sits entirely outside the
        // "recently due" window would otherwise contain no OVERDUE installment;
        // force the first one so the status is always backed by the schedule.
        val needsForcedOverdue =
            (loanStatus == LoanStatus.OVERDUE || loanStatus == LoanStatus.DEFAULTED) &&
                schedule.none { it.status == InstallmentStatus.OVERDUE }
        return if (needsForcedOverdue) {
            schedule.mapIndexed { position, installment ->
                if (position == 0) {
                    installment.copy(status = InstallmentStatus.OVERDUE, paidOn = null)
                } else {
                    installment
                }
            }
        } else {
            schedule
        }
    }

    /** Installment statuses are derived so they always agree with the loan status. */
    private fun installmentStatus(
        dueDate: LocalDate,
        loanStatus: LoanStatus,
        isLast: Boolean,
    ): InstallmentStatus =
        when (loanStatus) {
            LoanStatus.PAID_OFF -> InstallmentStatus.PAID
            LoanStatus.OVERDUE, LoanStatus.DEFAULTED ->
                when {
                    dueDate.isBefore(today.minusMonths(2)) -> InstallmentStatus.PAID
                    dueDate.isBefore(today) -> InstallmentStatus.OVERDUE
                    dueDate.isBefore(today.plusDays(14)) -> InstallmentStatus.DUE
                    else -> InstallmentStatus.UPCOMING
                }
            LoanStatus.ACTIVE ->
                when {
                    // A fully-elapsed schedule still owes its final installment,
                    // otherwise the loan would read ACTIVE with zero outstanding.
                    dueDate.isBefore(today) -> if (isLast) InstallmentStatus.DUE else InstallmentStatus.PAID
                    dueDate.isBefore(today.plusDays(14)) -> InstallmentStatus.DUE
                    else -> InstallmentStatus.UPCOMING
                }
        }
}
