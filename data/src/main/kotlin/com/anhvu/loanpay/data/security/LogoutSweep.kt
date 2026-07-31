package com.anhvu.loanpay.data.security

import com.anhvu.loanpay.data.cache.LoanCache
import com.anhvu.loanpay.domain.outbox.Outbox
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

/**
 * The user-data half of the logout sweep: cached loans (PII) and queued
 * outbox operations. The token itself is wiped by the session store, which
 * delegates here so the full sweep stays ONE call — and this piece stays
 * JVM-testable while the Keystore-bound token code cannot be.
 */
@Singleton
class LogoutSweep
    @Inject
    constructor(
        private val loanCache: LoanCache,
        private val outbox: Provider<Outbox>,
    ) {
        suspend fun wipeUserData() {
            loanCache.clear()
            outbox.get().clear()
        }
    }
