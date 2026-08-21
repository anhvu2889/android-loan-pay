package com.anhvu.loanpay.data.oauth

import com.anhvu.loanpay.data.environment.AppEnvironment
import com.anhvu.loanpay.data.environment.EnvironmentProvider
import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.data.fake.FakeEndpoint
import com.anhvu.loanpay.data.fake.FakeGateway
import com.anhvu.loanpay.data.remote.AuthorizationCodeRequestDto
import com.anhvu.loanpay.data.remote.TokenApi
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.time.AppClock
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.time.Duration
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Redeems an authorization code + verifier for a token pair. */
interface TokenExchanger {
    suspend fun exchange(
        code: String,
        verifier: String,
    ): SessionToken
}

/**
 * The in-process identity provider — the FakeGateway twin of the mock
 * server's /authorize + /token. It validates like a real IdP: codes are
 * single-use, bound to the challenge they were authorized with, and
 * redeemable ONLY with the verifier that hashes to that challenge.
 */
@Singleton
class FakeIdentityProvider
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : TokenExchanger {
        private val pendingCodes = mutableMapOf<String, String>()

        /** The "browser leg": /authorize issuing a code bound to the challenge. */
        fun authorize(codeChallenge: String): String {
            val code = "fake-code-${UUID.randomUUID()}"
            synchronized(pendingCodes) { pendingCodes[code] = codeChallenge }
            return code
        }

        override suspend fun exchange(
            code: String,
            verifier: String,
        ): SessionToken =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOGIN) {
                    val challenge = synchronized(pendingCodes) { pendingCodes.remove(code) }
                    // FINTECH: the PKCE check — no code is accepted without the
                    // verifier that hashes to its challenge. A replayed or
                    // stolen code dies here as a real 401.
                    if (challenge == null || PkcePair.challengeFor(verifier) != challenge) {
                        throw unauthorized()
                    }
                    SessionToken(
                        value = "fake-oauth-access-${UUID.randomUUID()}",
                        expiresAt = clock.now().plus(ACCESS_TOKEN_LIFETIME),
                        refreshValue = "fake-oauth-refresh-${UUID.randomUUID()}",
                    )
                }
            }

        @Suppress("MagicNumber")
        private fun unauthorized(): HttpException = HttpException(Response.error<Any>(401, "".toResponseBody()))

        private companion object {
            val ACCESS_TOKEN_LIFETIME: Duration = Duration.ofMinutes(5)
        }
    }

/** The wire leg: POST /token with grant_type=authorization_code. */
@Singleton
class RemoteTokenExchanger
    @Inject
    constructor(
        private val api: TokenApi,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : TokenExchanger {
        override suspend fun exchange(
            code: String,
            verifier: String,
        ): SessionToken =
            mappingErrors(errorMapper) {
                val pair =
                    api.exchange(
                        AuthorizationCodeRequestDto(
                            code = code,
                            codeVerifier = verifier,
                            redirectUri = OAuthConfig.REDIRECT_URI,
                        ),
                    )
                SessionToken(
                    value = pair.accessToken ?: throw DomainError.InvalidData(keyPath = "token.access_token"),
                    expiresAt =
                        clock.now().plus(
                            Duration.ofSeconds(pair.expiresInSeconds ?: DEFAULT_LIFETIME_SECONDS),
                        ),
                    refreshValue = pair.refreshToken,
                )
            }

        private companion object {
            const val DEFAULT_LIFETIME_SECONDS = 300L
        }
    }

@Singleton
class SwitchingTokenExchanger
    @Inject
    constructor(
        private val fake: FakeIdentityProvider,
        private val remote: RemoteTokenExchanger,
        private val environment: EnvironmentProvider,
    ) : TokenExchanger {
        override suspend fun exchange(
            code: String,
            verifier: String,
        ): SessionToken =
            when (environment.environment.value) {
                AppEnvironment.FAKE_IN_PROCESS -> fake.exchange(code, verifier)
                AppEnvironment.REMOTE_LOCALHOST -> remote.exchange(code, verifier)
            }
    }
