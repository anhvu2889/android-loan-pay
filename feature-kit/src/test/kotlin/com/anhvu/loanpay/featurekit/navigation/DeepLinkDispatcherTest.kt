package com.anhvu.loanpay.featurekit.navigation

import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.NavigationIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLinkDispatcherTest {
    private class RecordingLogger : AppLogger {
        val warnings = mutableListOf<String>()

        override fun debug(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun warn(
            category: LogCategory,
            message: String,
        ) {
            warnings += message
        }

        override fun error(
            category: LogCategory,
            message: String,
            throwable: Throwable?,
        ) = Unit
    }

    private class StubHandler(
        override val uriPrefix: String,
    ) : DeepLinkHandler {
        val received = mutableListOf<DeepLink>()

        override fun handle(link: DeepLink): DeepLinkResult {
            received += link
            return DeepLinkResult.Handled(NavigationIntent(route = "route-$uriPrefix"))
        }
    }

    private val logger = RecordingLogger()
    private val loans = StubHandler("loans")
    private val payment = StubHandler("payment")
    private val dispatcher = DeepLinkDispatcher(listOf(loans, payment), logger)

    @Test
    fun `routes by prefix to the owning handler only`() {
        val result = dispatcher.dispatch("loanpay://payment/loan-001/methods")

        assertTrue(result is DeepLinkResult.Handled)
        assertEquals(listOf("loan-001", "methods"), payment.received.single().segments)
        assertTrue(loans.received.isEmpty())
    }

    @Test
    fun `unknown prefix is logged and dropped`() {
        val result = dispatcher.dispatch("loanpay://promo/summer")

        assertEquals(DeepLinkResult.NotRecognized, result)
        assertTrue(logger.warnings.single().contains("unknown prefix"))
    }

    @Test
    fun `unparseable link is logged and dropped without reaching handlers`() {
        val result = dispatcher.dispatch("https://evil.example/loans/1")

        assertEquals(DeepLinkResult.NotRecognized, result)
        assertTrue(loans.received.isEmpty())
        assertTrue(logger.warnings.single().contains("unparseable"))
    }
}
