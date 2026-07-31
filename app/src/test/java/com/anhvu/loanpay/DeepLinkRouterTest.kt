package com.anhvu.loanpay

import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.session.SessionController
import com.anhvu.loanpay.domain.session.SessionState
import com.anhvu.loanpay.featurekit.contracts.DeepLink
import com.anhvu.loanpay.featurekit.contracts.DeepLinkHandler
import com.anhvu.loanpay.featurekit.contracts.DeepLinkResult
import com.anhvu.loanpay.featurekit.contracts.NavigationIntent
import com.anhvu.loanpay.featurekit.navigation.DeepLinkDispatcher
import com.anhvu.loanpay.featurekit.navigation.PendingDestinationStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DeepLinkRouterTest {
    private object NoOpLogger : AppLogger {
        override fun debug(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun warn(
            category: LogCategory,
            message: String,
        ) = Unit

        override fun error(
            category: LogCategory,
            message: String,
            throwable: Throwable?,
        ) = Unit
    }

    private class FakeSession(
        initial: SessionState,
    ) : SessionController {
        val current = MutableStateFlow(initial)

        override val state: Flow<SessionState> = current

        override fun unlock() = Unit

        override suspend fun logout() = Unit

        override fun appBackgrounded() = Unit

        override suspend fun appForegrounded() = Unit
    }

    private class GuardedHandler : DeepLinkHandler {
        override val uriPrefix: String = "loans"

        override fun handle(link: DeepLink): DeepLinkResult =
            DeepLinkResult.RequiresAuth(NavigationIntent(route = "detail:${link.segments.first()}"))
    }

    private class PublicHandler : DeepLinkHandler {
        override val uriPrefix: String = "support"

        override fun handle(link: DeepLink): DeepLinkResult =
            DeepLinkResult.Handled(NavigationIntent(route = "support:${link.segments.last()}"))
    }

    private val pending = PendingDestinationStore()

    private fun router(session: SessionState): DeepLinkRouter =
        DeepLinkRouter(
            dispatcher = DeepLinkDispatcher(listOf(GuardedHandler(), PublicHandler()), NoOpLogger),
            sessionController = FakeSession(session),
            pendingDestinations = pending,
            logger = NoOpLogger,
        )

    @Test
    fun `guarded link with an active session navigates immediately`() =
        runTest {
            val router = router(SessionState.ACTIVE)
            val emitted = mutableListOf<NavigationIntent>()
            val job = launch { router.intents.collect { emitted += it } }
            runCurrent()

            router.handle("loanpay://loans/loan-001")
            runCurrent()

            assertEquals("detail:loan-001", emitted.single().route)
            assertNull(pending.consume())
            job.cancel()
        }

    @Test
    fun `guarded link while logged out parks in the pending store — consumed once`() =
        runTest {
            val router = router(SessionState.LOGGED_OUT)
            val emitted = mutableListOf<NavigationIntent>()
            val job = launch { router.intents.collect { emitted += it } }
            runCurrent()

            router.handle("loanpay://loans/loan-001")
            runCurrent()

            assertTrue(emitted.isEmpty())
            // The auth flow consumes it EXACTLY once — the second read is null,
            // so a later unlock cannot re-fire the link.
            assertEquals("detail:loan-001", pending.consume())
            assertNull(pending.consume())
            job.cancel()
        }

    @Test
    fun `public link navigates regardless of session`() =
        runTest {
            val router = router(SessionState.LOGGED_OUT)
            val emitted = mutableListOf<NavigationIntent>()
            val job = launch { router.intents.collect { emitted += it } }
            runCurrent()

            router.handle("loanpay://support/callback/billing")
            runCurrent()

            assertEquals("support:billing", emitted.single().route)
            job.cancel()
        }

    @Test
    fun `unknown links go nowhere`() =
        runTest {
            val router = router(SessionState.ACTIVE)
            val emitted = mutableListOf<NavigationIntent>()
            val job = launch { router.intents.collect { emitted += it } }
            runCurrent()

            router.handle("loanpay://promo/summer")
            router.handle(null)
            runCurrent()

            assertTrue(emitted.isEmpty())
            assertNull(pending.consume())
            job.cancel()
        }
}
