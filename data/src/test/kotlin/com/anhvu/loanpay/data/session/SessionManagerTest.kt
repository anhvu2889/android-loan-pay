package com.anhvu.loanpay.data.session

import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.session.SessionState
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SessionManagerTest {
    private class FakeSessionStore : SessionStore {
        private val tokenFlow = MutableStateFlow<SessionToken?>(null)
        var clearTokenCalls = 0
        var clearAllCalls = 0

        override val token: Flow<SessionToken?> = tokenFlow

        override suspend fun save(token: SessionToken) {
            tokenFlow.value = token
        }

        override suspend fun clearToken() {
            clearTokenCalls++
            tokenFlow.value = null
        }

        override suspend fun clearAll() {
            clearAllCalls++
            tokenFlow.value = null
        }
    }

    /** Hand-advanced clock — inactivity is tested by MOVING TIME, not waiting. */
    private class MutableClock : AppClock {
        var now: Instant = Instant.parse("2026-07-30T10:00:00Z")

        override fun now(): Instant = now

        fun advance(duration: Duration) {
            now += duration
        }
    }

    private val store = FakeSessionStore()
    private val clock = MutableClock()
    private val manager =
        SessionManager(
            sessionStore = store,
            clock = clock,
            policy = SessionPolicy(inactivityTimeout = Duration.ofMinutes(5)),
        )

    private suspend fun login() {
        store.save(SessionToken(value = "token", expiresAt = clock.now().plusSeconds(1_800)))
    }

    @Test
    fun `no token means logged out`() =
        runTest {
            assertEquals(SessionState.LOGGED_OUT, manager.state.first())
        }

    @Test
    fun `a token without unlock is locked, unlock activates`() =
        runTest {
            login()
            assertEquals(SessionState.LOCKED, manager.state.first())

            manager.unlock()
            assertEquals(SessionState.ACTIVE, manager.state.first())
        }

    @Test
    fun `short backgrounding keeps the session active`() =
        runTest {
            login()
            manager.unlock()

            manager.appBackgrounded()
            clock.advance(Duration.ofMinutes(4))
            manager.appForegrounded()

            assertEquals(SessionState.ACTIVE, manager.state.first())
            assertEquals(0, store.clearTokenCalls)
        }

    @Test
    fun `five minutes backgrounded clears the session and requires full re-auth`() =
        runTest {
            login()
            manager.unlock()

            manager.appBackgrounded()
            clock.advance(Duration.ofMinutes(5))
            manager.appForegrounded()

            assertEquals(SessionState.LOGGED_OUT, manager.state.first())
            assertEquals(1, store.clearTokenCalls)
        }

    @Test
    fun `foreground without a prior background is a no-op`() =
        runTest {
            login()
            manager.unlock()

            manager.appForegrounded()

            assertEquals(SessionState.ACTIVE, manager.state.first())
        }

    @Test
    fun `logout locks the process AND runs the full sweep`() =
        runTest {
            login()
            manager.unlock()

            manager.logout()

            assertEquals(SessionState.LOGGED_OUT, manager.state.first())
            assertEquals(1, store.clearAllCalls)
        }

    @Test
    fun `re-login after timeout still requires a fresh unlock`() =
        runTest {
            login()
            manager.unlock()
            manager.appBackgrounded()
            clock.advance(Duration.ofMinutes(10))
            manager.appForegrounded()

            login()

            // The in-process unlock flag was reset — biometric gate again.
            assertEquals(SessionState.LOCKED, manager.state.first())
        }
}
