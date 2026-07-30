package com.anhvu.loanpay.feature.payment.deeplink

import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.PaymentRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class PaymentDeepLinkHandlerTest {
    private val handler = PaymentDeepLinkHandler()

    private fun link(vararg segments: String) = DeepLink("payment", segments.toList())

    @Test
    fun `the multi-segment methods path parses into the payment route`() {
        val result = handler.handle(link("loan-001", "methods")) as DeepLinkResult.RequiresAuth

        assertEquals(PaymentRoute(loanId = "loan-001"), result.intent.route)
    }

    @Test
    fun `anything but the exact methods shape is dropped`() {
        listOf(
            link(),
            link("loan-001"),
            link("loan-001", "pay"),
            link("loan-001", "methods", "extra"),
            link("LOAN", "methods"),
            link("a".repeat(41), "methods"),
        ).forEach { candidate ->
            assertEquals(
                "$candidate must be dropped",
                DeepLinkResult.NotRecognized,
                handler.handle(candidate),
            )
        }
    }
}
