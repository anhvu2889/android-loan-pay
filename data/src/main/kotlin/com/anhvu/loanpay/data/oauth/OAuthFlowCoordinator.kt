package com.anhvu.loanpay.data.oauth

import com.anhvu.loanpay.data.di.REMOTE_BASE_URL
import com.anhvu.loanpay.domain.auth.OAuthAuthorizationRequest
import com.anhvu.loanpay.domain.auth.OAuthClient
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.repository.SessionToken
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

object OAuthConfig {
    const val CLIENT_ID = "loanpay-android"
    const val REDIRECT_URI = "loanpay://oauth/callback"
}

/**
 * Owns the pending PKCE session: mints verifier + state on begin, redeems
 * the callback on complete. The verifier NEVER leaves this class except
 * inside the direct token exchange; the browser leg only ever sees its
 * hash.
 *
 * FINTECH: state is the CSRF check for the redirect — a callback whose
 * state does not echo the pending session is someone else's flow (or an
 * injection), and it ABORTS the pending session entirely: the next login
 * attempt starts from scratch, no retry against the stale verifier.
 */
@Singleton
class OAuthFlowCoordinator
    @Inject
    constructor(
        private val exchanger: TokenExchanger,
        private val random: SecureRandom,
    ) : OAuthClient {
        private data class PendingAuthorization(
            val verifier: String,
            val state: String,
        )

        @Volatile
        private var pending: PendingAuthorization? = null

        override suspend fun beginAuthorization(): OAuthAuthorizationRequest {
            val pkce = PkcePair.generate(random)
            val state = randomState()
            pending = PendingAuthorization(verifier = pkce.verifier, state = state)
            // The (String, String) overload: the Charset one needs API 33.
            val redirect = URLEncoder.encode(OAuthConfig.REDIRECT_URI, "UTF-8")
            val url =
                REMOTE_BASE_URL +
                    "authorize" +
                    "?response_type=code" +
                    "&client_id=${OAuthConfig.CLIENT_ID}" +
                    "&redirect_uri=$redirect" +
                    "&state=$state" +
                    "&code_challenge=${pkce.challenge}" +
                    "&code_challenge_method=S256"
            return OAuthAuthorizationRequest(authorizeUrl = url, state = state)
        }

        override suspend fun completeAuthorization(
            code: String,
            state: String,
        ): SessionToken {
            val current = pending
            // Abort-on-mismatch: the pending session dies either way — a
            // failed CSRF check must not leave a verifier lying around for a
            // second, better-crafted callback.
            pending = null
            if (current == null || current.state != state) {
                throw DomainError.Unauthorized
            }
            return exchanger.exchange(code = code, verifier = current.verifier)
        }

        private fun randomState(): String {
            val bytes = ByteArray(STATE_BYTES)
            random.nextBytes(bytes)
            return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }

        private companion object {
            const val STATE_BYTES = 32
        }
    }
