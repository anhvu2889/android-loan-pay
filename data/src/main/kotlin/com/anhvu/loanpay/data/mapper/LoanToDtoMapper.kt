package com.anhvu.loanpay.data.mapper

import com.anhvu.loanpay.data.dto.InstallmentDto
import com.anhvu.loanpay.data.dto.LoanDto
import com.anhvu.loanpay.domain.model.Installment
import com.anhvu.loanpay.domain.model.Loan

/**
 * Domain → DTO, for writing the cache file. The cache stores the WIRE shape:
 * money as decimal strings, dates as ISO — the same representation that
 * already has validated parse/serialize paths, instead of a second format.
 */
fun Loan.toDto(): LoanDto =
    LoanDto(
        id = id.value,
        customerName = customerName,
        deviceModel = deviceModel,
        deviceImageUrl = deviceImageUrl,
        currency = principal.currency.currencyCode,
        principal = principal.amount.toPlainString(),
        outstanding = outstanding.amount.toPlainString(),
        status = status.name,
        startDate = startDate.toString(),
        installments = installments.map { it.toDto() },
    )

fun Installment.toDto(): InstallmentDto =
    InstallmentDto(
        index = index,
        dueDate = dueDate.toString(),
        amount = amount.amount.toPlainString(),
        status = status.name,
        paidOn = paidOn?.toString(),
    )
