package com.anhvu.loanpay.domain.auth

import com.anhvu.loanpay.domain.repository.SessionToken

/**
 * The OAuth authorization-code flow as the login feature sees it: mint an
 * authorize URL (PKCE + state live INSIDE the implementation and never
 * cross this seam), then redeem the callback for a session.
 *
 * FINTECH: the invariant is enforced behind completeAuthorization — no
 * authorization code is accepted without its matching verifier, and a
 * state mismatch ABORTS the pending flow rather than retrying it.
 */
interface OAuthClient {
    suspend fun beginAuthorization(): OAuthAuthorizationRequest

    suspend fun completeAuthorization(
        code: String,
        state: String,
    ): SessionToken
}

data class OAuthAuthorizationRequest(
    val authorizeUrl: String,
    val state: String,
)
