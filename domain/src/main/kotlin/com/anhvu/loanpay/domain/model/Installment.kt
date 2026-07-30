package com.anhvu.loanpay.domain.model

import com.anhvu.loanpay.domain.money.Money
import java.time.LocalDate

data class Installment(
    val index: Int,
    val dueDate: LocalDate,
    val amount: Money,
    val status: InstallmentStatus,
    val paidOn: LocalDate?,
)
