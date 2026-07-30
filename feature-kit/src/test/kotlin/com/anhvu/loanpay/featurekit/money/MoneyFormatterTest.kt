package com.anhvu.loanpay.featurekit.money

import com.anhvu.loanpay.domain.money.Money
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Currency
import java.util.Locale

class MoneyFormatterTest {
    private val usd = Currency.getInstance("USD")
    private val vnd = Currency.getInstance("VND")

    @Test
    fun `display renders exact minor units in a fixed locale`() {
        assertEquals("$412.50", MoneyFormatter.display(Money.of("412.50", usd), Locale.US))
        assertEquals("$0.05", MoneyFormatter.display(Money.of("0.05", usd), Locale.US))
    }

    @Test
    fun `display respects zero-decimal currencies`() {
        assertEquals("₫15,000", MoneyFormatter.display(Money.of("15000", vnd), Locale.US))
    }

    @Test
    fun `spoken reads currency by name, never digit by digit`() {
        assertEquals(
            "412 US Dollar and 50 cents",
            MoneyFormatter.spoken(Money.of("412.50", usd), Locale.US),
        )
        assertEquals(
            "300 US Dollar",
            MoneyFormatter.spoken(Money.of("300.00", usd), Locale.US),
        )
    }

    @Test
    fun `compact shortens thousands for chart axes`() {
        assertEquals("$1.2k", MoneyFormatter.compact(Money.of("1200.00", usd), Locale.US))
        assertEquals("$950.00", MoneyFormatter.compact(Money.of("950.00", usd), Locale.US))
    }
}
