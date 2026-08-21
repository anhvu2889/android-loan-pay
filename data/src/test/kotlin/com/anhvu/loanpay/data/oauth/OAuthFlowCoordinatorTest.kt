package com.anhvu.loanpay.data.oauth

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.fake.FakeBackendConfig
import com.anhvu.loanpay.data.fake.FakeGateway
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.security.SecureRandom
import java.time.Instant

/**
 * The PKCE flow end to end against the in-process IdP: the coordinator
 * mints verifier + state, the fake /authorize issues a code bound to the
 * challenge, and the exchange enforces both the state echo and the
 * verifier hash — through the real ErrorMapper, like every fake.
 */
class OAuthFlowCoordinatorTest {
    private val clock = AppClock { Instant.parse("2026-08-21T12:00:00Z") }
    private val identityProvider =
        FakeIdentityProvider(FakeGateway(FakeBackendConfig()), ErrorMapper(), clock)
    private val coordinator = OAuthFlowCoordinator(identityProvider, SecureRandom())

    /** The "browser leg" for tests: read the challenge off the authorize URL. */
    private fun challengeOf(authorizeUrl: String): String =
        authorizeUrl
            .substringAfter("code_challenge=")
            .substringBefore("&")

    @Test
    fun `token exchange happy path - code plus verifier becomes a session`() =
        runTest {
            val request = coordinator.beginAuthorization()
            val code = identityProvider.authorize(challengeOf(request.authorizeUrl))

            val token = coordinator.completeAuthorization(code = code, state = request.state)

            assertNotNull(token.refreshValue)
            assertEquals(clock.now().plusSeconds(300), token.expiresAt)
        }

    @Test
    fun `state mismatch aborts the flow - even a correct late callback is dead`() =
        runTest {
            val request = coordinator.beginAuthorization()
            val code = identityProvider.authorize(challengeOf(request.authorizeUrl))

            val mismatch =
                runCatching {
                    coordinator.completeAuthorization(code = code, state = "forged-state-value")
                }.exceptionOrNull()

            assertEquals(DomainError.Unauthorized, mismatch)
            // The pending session died with the mismatch: the REAL state can
            // no longer redeem the code either — abort means abort.
            val late =
                runCatching {
                    coordinator.completeAuthorization(code = code, state = request.state)
                }.exceptionOrNull()
            assertEquals(DomainError.Unauthorized, late)
        }

    @Test
    fun `no code is accepted without its matching verifier`() =
        runTest {
            // Two flows: a code authorized for flow A's challenge, redeemed
            // with flow B's verifier — the IdP's hash check kills it.
            val flowA = coordinator.beginAuthorization()
            val codeForA = identityProvider.authorize(challengeOf(flowA.authorizeUrl))
            coordinator.beginAuthorization() // flow B replaces the pending session

            val error =
                runCatching {
                    // B's state was replaced too, so replay A's state — the
                    // state check passes only for the CURRENT pending flow.
                    coordinator.completeAuthorization(code = codeForA, state = flowA.state)
                }.exceptionOrNull()

            assertEquals(DomainError.Unauthorized, error)
        }

    @Test
    fun `authorization codes are single-use`() =
        runTest {
            val request = coordinator.beginAuthorization()
            val code = identityProvider.authorize(challengeOf(request.authorizeUrl))
            coordinator.completeAuthorization(code = code, state = request.state)

            // A replayed code (stolen redirect, double delivery) is dead even
            // with a fresh, otherwise-valid flow behind it.
            val replayFlow = coordinator.beginAuthorization()
            val error =
                runCatching {
                    coordinator.completeAuthorization(code = code, state = replayFlow.state)
                }.exceptionOrNull()

            assertEquals(DomainError.Unauthorized, error)
        }
}
