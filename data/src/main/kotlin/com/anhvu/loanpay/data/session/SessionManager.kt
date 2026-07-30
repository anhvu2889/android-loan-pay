package com.anhvu.loanpay.data.session

import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.session.SessionController
import com.anhvu.loanpay.domain.session.SessionState
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Derives the app-level SessionState and owns the inactivity timeout.
 *
 * KOTLIN: state is a COLD combine of two sources of truth (persisted token,
 * in-process unlock flag) — there is no third mutable "sessionState" field
 * that could drift from them.
 */
@Singleton
class SessionManager
    @Inject
    constructor(
        private val sessionStore: SessionStore,
        private val clock: AppClock,
        private val policy: SessionPolicy,
    ) : SessionController {
        /** WHY: unlock is PER PROCESS — a fresh process always re-gates on biometrics. */
        private val unlocked = MutableStateFlow(false)
        private var backgroundedAt: Instant? = null

        override val state: Flow<SessionState> =
            combine(sessionStore.token, unlocked) { token, isUnlocked ->
                when {
                    token == null -> SessionState.LOGGED_OUT
                    !isUnlocked -> SessionState.LOCKED
                    else -> SessionState.ACTIVE
                }
            }

        override fun unlock() {
            unlocked.value = true
        }

        override suspend fun logout() {
            unlocked.value = false
            sessionStore.clearAll()
        }

        override fun appBackgrounded() {
            backgroundedAt = clock.now()
        }

        /**
         * FINTECH: the inactivity timeout. Five minutes backgrounded ends the
         * SESSION (token cleared, biometric + login required again) — a phone
         * handed around a market stall must not come back to an open loan book.
         */
        override suspend fun appForegrounded() {
            val at = backgroundedAt ?: return
            backgroundedAt = null
            if (Duration.between(at, clock.now()) >= policy.inactivityTimeout) {
                unlocked.value = false
                sessionStore.clearToken()
            }
        }
    }

data class SessionPolicy(
    val inactivityTimeout: Duration,
) {
    companion object {
        val default: SessionPolicy = SessionPolicy(inactivityTimeout = Duration.ofMinutes(5))
    }
}
