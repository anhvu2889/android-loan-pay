package com.anhvu.loanpay.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Holds the authenticated session. Implementations keep the token in
 * hardware-backed storage; this interface deliberately cannot express
 * "export the token somewhere else".
 */
interface SessionStore {
    /** KOTLIN: a hot observable of auth state — null means logged out. */
    val token: Flow<SessionToken?>

    suspend fun save(token: SessionToken)

    /**
     * Drops the token only — used by the inactivity timeout, where the
     * SESSION is over but the device is still the user's (cache stays).
     */
    suspend fun clearToken()

    /**
     * The single logout sweep.
     * FINTECH: logout is a DATA-DESTRUCTION event, not a navigation event —
     * token, cached loans (PII) and queued outbox operations all belong to
     * the departing user and are wiped in one call, so no call site can
     * forget one of them.
     */
    suspend fun clearAll()
}
