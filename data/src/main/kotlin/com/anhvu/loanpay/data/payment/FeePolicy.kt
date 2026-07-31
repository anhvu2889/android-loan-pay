package com.anhvu.loanpay.data.payment

import com.anhvu.loanpay.domain.money.Money
import java.math.BigDecimal

/**
 * The processing-fee formula: 1% of the amount, floored at $0.50.
 * FINTECH: one object, used by BOTH the fake and the Retrofit repository —
 * a fee that differs between environments would make every remote test of
 * payment totals meaningless.
 */
object FeePolicy {
    private val RATE = BigDecimal("0.01")
    private val FLOOR = BigDecimal("0.50")

    fun quote(amount: Money): Money {
        val percentage = Money.of(amount.amount.multiply(RATE), amount.currency)
        val floor = Money.of(FLOOR, amount.currency)
        return maxOf(percentage, floor)
    }
}
