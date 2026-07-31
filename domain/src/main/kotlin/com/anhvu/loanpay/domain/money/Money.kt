package com.anhvu.loanpay.domain.money

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Currency

/**
 * The single money representation in the app.
 *
 * FINTECH: money is BigDecimal ONLY. `Double` cannot represent most decimal
 * fractions exactly (0.1 + 0.2 != 0.3 in binary floating point), and a loan
 * book that drifts by a cent per operation is a regulatory incident, not a
 * rounding quirk. See MoneyTest for the demonstration.
 *
 * KOTLIN: a data class rather than a value class — value classes wrap exactly
 * one field, and Money is only meaningful as amount + currency. Equality,
 * hashCode and copy from the data class are exactly the semantics we want.
 */
data class Money(
    val amount: BigDecimal,
    val currency: Currency,
) : Comparable<Money> {
    init {
        // FINTECH: scale is pinned to the currency's minor unit at the edge of
        // the type. A Money can never carry sub-cent precision an API or UI
        // could misread; rounding happens once, in [of], never implicitly.
        require(amount.scale() == currency.defaultFractionDigits) {
            "Money amount must have scale ${currency.defaultFractionDigits} for ${currency.currencyCode}"
        }
    }

    operator fun plus(other: Money): Money {
        requireSameCurrency(other)
        return copy(amount = amount + other.amount)
    }

    operator fun minus(other: Money): Money {
        requireSameCurrency(other)
        return copy(amount = amount - other.amount)
    }

    operator fun times(quantity: Int): Money =
        copy(amount = (amount * quantity.toBigDecimal()).setScale(amount.scale()))

    val isZero: Boolean get() = amount.signum() == 0

    val isPositive: Boolean get() = amount.signum() > 0

    override fun compareTo(other: Money): Int {
        requireSameCurrency(other)
        return amount.compareTo(other.amount)
    }

    private fun requireSameCurrency(other: Money) {
        // FINTECH: cross-currency arithmetic is always a bug, never a feature —
        // fail loudly instead of silently picking one side's currency.
        require(currency == other.currency) {
            "Cannot combine ${currency.currencyCode} with ${other.currency.currencyCode}"
        }
    }

    companion object {
        /**
         * The one place a raw decimal becomes Money. Rounds HALF_EVEN
         * (banker's rounding) to the currency's minor unit.
         *
         * FINTECH: HALF_EVEN is the conventional choice for financial
         * aggregation because it does not bias totals upward the way
         * HALF_UP does over many operations.
         */
        fun of(
            amount: BigDecimal,
            currency: Currency,
        ): Money = Money(amount.setScale(currency.defaultFractionDigits, RoundingMode.HALF_EVEN), currency)

        fun of(
            amount: String,
            currency: Currency,
        ): Money = of(BigDecimal(amount), currency)

        fun zero(currency: Currency): Money = of(BigDecimal.ZERO, currency)
    }
}
