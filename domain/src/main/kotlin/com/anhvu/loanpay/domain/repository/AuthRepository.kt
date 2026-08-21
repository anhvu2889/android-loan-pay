package com.anhvu.loanpay.domain.repository

import java.time.Instant

interface AuthRepository {
    suspend fun login(
        username: String,
        password: String,
    ): SessionToken

    /**
     * Exchanges a refresh token for a fresh access/refresh pair.
     *
     * FINTECH: refresh tokens are single-use — a successful exchange
     * invalidates the presented token (rotation), so a stolen-and-replayed
     * refresh token fails loudly instead of silently minting sessions.
     * A rejected refresh token surfaces as [DomainError.Unauthorized] like
     * any other dead credential.
     */
    suspend fun refresh(refreshToken: String): SessionToken
}

/**
 * The standard token pair: a short-lived access token that rides on every
 * request, and a longer-lived refresh token whose ONLY job is minting the
 * next pair. [refreshValue] is nullable because a session may predate the
 * pair model (or come from a backend that issues none) — such a session
 * simply has no recovery path and expires the way it always did.
 */
data class SessionToken(
    val value: String,
    val expiresAt: Instant,
    val refreshValue: String? = null,
)
