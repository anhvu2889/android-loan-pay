package com.anhvu.loanpay.feature.support

import com.anhvu.loanpay.feature.support.deeplink.SupportDeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import org.junit.Assert.assertEquals
import org.junit.Test

class SupportDeepLinkHandlerTest {
    private val handler = SupportDeepLinkHandler()

    private fun link(vararg segments: String) = DeepLink("support", segments.toList())

    @Test
    fun `callback topic links are PUBLIC — Handled, not RequiresAuth`() {
        val result = handler.handle(link("callback", "billing")) as DeepLinkResult.Handled

        assertEquals(SupportCallbackRoute(topic = "billing"), result.intent.route)
    }

    @Test
    fun `non-callback paths and hostile topics are dropped`() {
        listOf(
            link(),
            link("callback"),
            link("chat", "billing"),
            link("callback", "billing", "extra"),
            link("callback", "a".repeat(33)),
            link("callback", "Billing!"),
            link("callback", "../etc"),
        ).forEach { candidate ->
            assertEquals(
                "$candidate must be dropped",
                DeepLinkResult.NotRecognized,
                handler.handle(candidate),
            )
        }
    }
}
