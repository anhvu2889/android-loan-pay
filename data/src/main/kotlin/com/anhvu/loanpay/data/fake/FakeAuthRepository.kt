package com.anhvu.loanpay.data.fake

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.repository.AuthRepository
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.time.AppClock
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.time.Duration
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The fake identity server: issues short-lived access + refresh token pairs
 * and honors the refresh exchange.
 *
 * ARCH: the fake validates refresh tokens the way a real server would — it
 * only accepts tokens IT issued, and rotation makes each one single-use. A
 * fake that accepted anything would leave "refresh rejected" a dead branch
 * until staging.
 */
@Singleton
class FakeAuthRepository
    @Inject
    constructor(
        private val gateway: FakeGateway,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : AuthRepository {
        /** Refresh tokens this "server" has issued and not yet consumed. */
        private val validRefreshTokens = mutableSetOf<String>()

        override suspend fun login(
            username: String,
            password: String,
        ): SessionToken =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.LOGIN) { issuePair() }
            }

        override suspend fun refresh(refreshToken: String): SessionToken =
            mappingErrors(errorMapper) {
                gateway.call(FakeEndpoint.TOKEN_REFRESH) {
                    val accepted =
                        synchronized(validRefreshTokens) {
                            // FINTECH: single-use — a consumed (or never-issued)
                            // refresh token is a dead credential, and the server
                            // answers exactly like any other: 401.
                            validRefreshTokens.remove(refreshToken)
                        }
                    if (!accepted) throw unauthorized()
                    issuePair()
                }
            }

        private fun issuePair(): SessionToken {
            val refreshValue = "fake-refresh-${UUID.randomUUID()}"
            synchronized(validRefreshTokens) { validRefreshTokens.add(refreshValue) }
            return SessionToken(
                value = "fake-access-${UUID.randomUUID()}",
                expiresAt = clock.now().plus(ACCESS_TOKEN_LIFETIME),
                refreshValue = refreshValue,
            )
        }

        /** A real transport exception, so the real ErrorMapper does the mapping. */
        @Suppress("MagicNumber")
        private fun unauthorized(): HttpException = HttpException(Response.error<Any>(401, "".toResponseBody()))

        private companion object {
            /**
             * Short on purpose: the access token is the throwaway half of the
             * pair; the refresh exchange is the intended renewal path.
             */
            val ACCESS_TOKEN_LIFETIME: Duration = Duration.ofMinutes(5)
        }
    }
