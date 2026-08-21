package com.anhvu.loanpay.feature.auth.oauth

import app.cash.turbine.test
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class OAuthCallbackHandlerTest {
    private val store = OAuthCallbackStore()
    private val handler = OAuthCallbackHandler(store)

    private fun link(segment: String) = DeepLink("oauth", listOf(segment))

    @Test
    fun `a well-formed callback is consumed and lands in the store`() =
        runTest {
            val result = handler.handle(link("callback?code=mock-code-1234&state=st4te-5678"))

            assertEquals(DeepLinkResult.Consumed, result)
            store.callbacks.test {
                assertEquals(OAuthCallback(code = "mock-code-1234", state = "st4te-5678"), awaitItem())
            }
        }

    @Test
    fun `hostile or malformed callbacks are dropped before anything is published`() =
        runTest {
            listOf(
                DeepLink("oauth", emptyList()),
                link("callback"), // no query at all
                link("callback?code=mock-code-1234"), // state echo REQUIRED
                link("callback?state=st4te-5678"), // no code
                link("callback?code=mock-code-1234&state=st4te-5678&extra=1"), // unknown key
                link("callback?code=mock-code-1234&code=second&state=st4te-5678"), // duplicate
                link("callback?code=short&state=st4te-5678"), // under minimum length
                link("callback?code=${"a".repeat(129)}&state=st4te-5678"), // over cap
                link("callback?code=../../etc/passwd&state=st4te-5678"), // charset
                link("callback?code=mock code 1234&state=st4te-5678"), // spaces
                DeepLink("oauth", listOf("callback?code=mock-code-1234&state=st4te-5678", "extra")),
            ).forEach { candidate ->
                assertEquals(
                    "$candidate must be dropped",
                    DeepLinkResult.NotRecognized,
                    handler.handle(candidate),
                )
            }
            store.callbacks.test {
                expectNoEvents()
            }
        }
}
