package com.anhvu.loanpay.featurekit.money

import com.anhvu.loanpay.domain.money.Money
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/**
 * The single money-rendering path. Every visible amount in the app goes
 * through AmountText, and AmountText goes through here — one place to get
 * locale, grouping and minor units right.
 */
object MoneyFormatter {
    fun display(
        money: Money,
        locale: Locale = Locale.getDefault(),
    ): String {
        val format = NumberFormat.getCurrencyInstance(locale)
        format.currency = money.currency
        // FINTECH: the formatter must show EXACTLY the currency's minor units.
        // NumberFormat defaults respect the currency, but pinning them makes
        // "rendering rounded the amount" structurally impossible.
        format.minimumFractionDigits = money.currency.defaultFractionDigits
        format.maximumFractionDigits = money.currency.defaultFractionDigits
        return format.format(money.amount)
    }

    /**
     * How a screen reader should say the amount: "412 US dollars and 50
     * cents" — never "dollar sign four one two point five zero".
     * The a11y layer (AmountText) attaches this as the content description.
     */
    fun spoken(
        money: Money,
        locale: Locale = Locale.getDefault(),
    ): String {
        val digits = money.currency.defaultFractionDigits
        val currencyName = money.currency.getDisplayName(locale)
        val units = money.amount.setScale(0, java.math.RoundingMode.DOWN)
        if (digits == 0) {
            return "$units $currencyName"
        }
        val minor =
            money.amount
                .subtract(units)
                .movePointRight(digits)
                .abs()
                .toInt()
        return if (minor == 0) {
            "$units $currencyName"
        } else {
            "$units $currencyName and $minor ${minorUnitName(money)}"
        }
    }

    private fun minorUnitName(money: Money): String =
        when (money.currency.currencyCode) {
            "USD", "AUD", "CAD", "SGD" -> "cents"
            "EUR" -> "cents"
            "GBP" -> "pence"
            else -> "subunits"
        }

    /** Compact form for chart axes: "$1.2k". Display-only — never fed back into arithmetic. */
    fun compact(
        money: Money,
        locale: Locale = Locale.getDefault(),
    ): String {
        val thousand = BigDecimal(1_000)
        return if (money.amount.abs() >= thousand) {
            val scaled = money.amount.divide(thousand, 1, java.math.RoundingMode.HALF_EVEN)
            "${symbol(money, locale)}${scaled.stripTrailingZeros().toPlainString()}k"
        } else {
            display(money, locale)
        }
    }

    private fun symbol(
        money: Money,
        locale: Locale,
    ): String = money.currency.getSymbol(locale)
}
