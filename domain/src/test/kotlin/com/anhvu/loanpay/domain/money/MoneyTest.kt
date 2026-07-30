package com.anhvu.loanpay.domain.money

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.util.Currency

class MoneyTest {
    private val usd: Currency = Currency.getInstance("USD")
    private val vnd: Currency = Currency.getInstance("VND")

    @Test
    fun `decimal arithmetic is exact`() {
        // FINTECH: the whole reason Money exists. In Double arithmetic
        //   0.1 + 0.2 == 0.30000000000000004
        // so the equivalent Double-based assertion FAILS:
        //   assertEquals(0.3, 0.1 + 0.2, 0.0)  // AssertionError
        // BigDecimal("0.1") + BigDecimal("0.2") is exactly 0.3.
        val result = Money.of("0.10", usd) + Money.of("0.20", usd)

        assertEquals(Money.of("0.30", usd), result)
    }

    @Test
    fun `double accumulation drifts where money accumulation does not`() {
        // One hundred additions of one cent.
        var driftingDouble = 0.0
        repeat(100) { driftingDouble += 0.01 }
        // The Double total is NOT 1.0 — binary floating point has already lost the money.
        assertNotEquals(0, BigDecimal(driftingDouble).compareTo(BigDecimal.ONE))

        var money = Money.zero(usd)
        repeat(100) { money += Money.of("0.01", usd) }
        assertEquals(Money.of("1.00", usd), money)
    }

    @Test
    fun `of pins scale to the currency minor unit with bankers rounding`() {
        // HALF_EVEN: 0.125 rounds to 0.12 (toward the even neighbor), 0.135 to 0.14.
        assertEquals(BigDecimal("0.12"), Money.of("0.125", usd).amount)
        assertEquals(BigDecimal("0.14"), Money.of("0.135", usd).amount)
        // VND has zero minor units — scale is 0, not 2.
        assertEquals(BigDecimal("15000"), Money.of("15000.4", vnd).amount)
    }

    @Test
    fun `constructor rejects amounts with the wrong scale`() {
        assertThrows(IllegalArgumentException::class.java) {
            Money(BigDecimal("1.999"), usd)
        }
    }

    @Test
    fun `cross-currency arithmetic fails loudly`() {
        assertThrows(IllegalArgumentException::class.java) {
            Money.of("1.00", usd) + Money.of("1", vnd)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Money.of("1.00", usd).compareTo(Money.of("1", vnd))
        }
    }

    @Test
    fun `comparison and sign helpers`() {
        assertTrue(Money.of("2.00", usd) > Money.of("1.99", usd))
        assertTrue(Money.zero(usd).isZero)
        assertTrue(Money.of("0.01", usd).isPositive)
    }

    @Test
    fun `multiplication keeps scale`() {
        assertEquals(Money.of("35.97", usd), Money.of("11.99", usd) * 3)
    }
}
