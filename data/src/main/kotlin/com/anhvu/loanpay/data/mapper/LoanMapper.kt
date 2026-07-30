package com.anhvu.loanpay.data.mapper

import com.anhvu.loanpay.data.dto.InstallmentDto
import com.anhvu.loanpay.data.dto.LoanDto
import com.anhvu.loanpay.data.dto.PaymentMethodDto
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.model.Installment
import com.anhvu.loanpay.domain.model.InstallmentStatus
import com.anhvu.loanpay.domain.model.Loan
import com.anhvu.loanpay.domain.model.LoanId
import com.anhvu.loanpay.domain.model.LoanStatus
import com.anhvu.loanpay.domain.model.PaymentMethod
import com.anhvu.loanpay.domain.model.PaymentMethodId
import com.anhvu.loanpay.domain.money.Money
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Currency

/**
 * DTO → domain conversion with field-by-field validation. Every failure is
 * DomainError.InvalidData carrying the KEY PATH of the offending field —
 * enough to fix the backend bug, zero payload content in the diagnostic.
 */
fun LoanDto.toDomain(): Loan {
    val currency = parseCurrency(currency, keyPath = "loan.currency")
    return Loan(
        id = LoanId(id),
        customerName = customerName,
        deviceModel = deviceModel,
        deviceImageUrl = deviceImageUrl,
        principal = parseMoney(principal, currency, keyPath = "loan.principal"),
        outstanding = parseMoney(outstanding, currency, keyPath = "loan.outstanding"),
        status = parseEnum<LoanStatus>(status, keyPath = "loan.status"),
        startDate = parseDate(startDate, keyPath = "loan.startDate"),
        installments = installments.map { it.toDomain(currency) },
    )
}

fun InstallmentDto.toDomain(currency: Currency): Installment =
    Installment(
        index = index,
        dueDate = parseDate(dueDate, keyPath = "installment[$index].dueDate"),
        amount = parseMoney(amount, currency, keyPath = "installment[$index].amount"),
        status = parseEnum<InstallmentStatus>(status, keyPath = "installment[$index].status"),
        paidOn = paidOn?.let { parseDate(it, keyPath = "installment[$index].paidOn") },
    )

fun PaymentMethodDto.toDomain(): PaymentMethod =
    PaymentMethod(
        id = PaymentMethodId(id),
        label = label,
        kind = parseEnum<PaymentMethod.Kind>(kind, keyPath = "paymentMethod.kind"),
        lastFourDigits = lastFourDigits,
    )

private fun parseMoney(
    raw: String,
    currency: Currency,
    keyPath: String,
): Money =
    try {
        Money.of(BigDecimal(raw), currency)
    } catch (_: NumberFormatException) {
        throw DomainError.InvalidData(keyPath)
    }

private fun parseCurrency(
    raw: String,
    keyPath: String,
): Currency =
    try {
        Currency.getInstance(raw)
    } catch (_: IllegalArgumentException) {
        throw DomainError.InvalidData(keyPath)
    }

private fun parseDate(
    raw: String,
    keyPath: String,
): LocalDate =
    try {
        LocalDate.parse(raw)
    } catch (_: DateTimeParseException) {
        throw DomainError.InvalidData(keyPath)
    }

private inline fun <reified T : Enum<T>> parseEnum(
    raw: String,
    keyPath: String,
): T = enumValues<T>().firstOrNull { it.name == raw } ?: throw DomainError.InvalidData(keyPath)
