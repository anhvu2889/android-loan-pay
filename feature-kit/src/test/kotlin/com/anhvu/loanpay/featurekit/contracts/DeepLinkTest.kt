package com.anhvu.loanpay.featurekit.contracts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {
    @Test
    fun `parses feature id and segments`() {
        assertEquals(
            DeepLink("loans", listOf("loan-001")),
            DeepLink.parse("loanpay://loans/loan-001"),
        )
        assertEquals(
            DeepLink("payment", listOf("loan-001", "methods")),
            DeepLink.parse("loanpay://payment/loan-001/methods"),
        )
        assertEquals(
            DeepLink("support", listOf("callback", "billing")),
            DeepLink.parse("loanpay://support/callback/billing"),
        )
    }

    @Test
    fun `rejects foreign schemes and bare links`() {
        assertNull(DeepLink.parse("https://loans/loan-001"))
        assertNull(DeepLink.parse("loanpay:loans"))
        assertNull(DeepLink.parse("loanpay://"))
        assertNull(DeepLink.parse(""))
    }

    @Test
    fun `caps total length before parsing`() {
        val oversized = "loanpay://loans/" + "a".repeat(500)

        assertNull(DeepLink.parse(oversized))
    }

    @Test
    fun `empty path segments collapse`() {
        assertEquals(
            DeepLink("loans", listOf("x")),
            DeepLink.parse("loanpay://loans//x"),
        )
    }
}
