package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.data.error.ErrorMapper
import com.anhvu.loanpay.data.error.mappingErrors
import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.repository.SessionToken
import com.anhvu.loanpay.domain.time.AppClock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.POST
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The one place a refresh token becomes a new session. Both callers — the
 * 401-recovery Authenticator and any future proactive renewal — go through
 * this seam, and every failure leaves as DomainError.
 */
fun interface TokenRefresher {
    suspend fun refresh(refreshToken: String): SessionToken
}

/**
 * ARCH: /token rides its OWN Retrofit over a BARE OkHttp client (pinned,
 * correlation-id'd, but with no AuthInterceptor and no Authenticator). The
 * refresh call must never carry the very bearer token it exists to replace,
 * and must never recurse into the 401-recovery machinery when the refresh
 * token itself is rejected.
 */
interface TokenApi {
    @POST("token")
    suspend fun refresh(
        @Body request: TokenRefreshRequestDto,
    ): TokenPairDto

    /** The PKCE redemption: same endpoint, authorization_code grant. */
    @POST("token")
    suspend fun exchange(
        @Body request: AuthorizationCodeRequestDto,
    ): TokenPairDto
}

@Serializable
data class TokenRefreshRequestDto(
    @SerialName("grant_type") val grantType: String = "refresh_token",
    @SerialName("refresh_token") val refreshToken: String,
)

@Serializable
data class AuthorizationCodeRequestDto(
    @SerialName("grant_type") val grantType: String = "authorization_code",
    @SerialName("code") val code: String,
    @SerialName("code_verifier") val codeVerifier: String,
    @SerialName("redirect_uri") val redirectUri: String,
)

@Serializable
data class TokenPairDto(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresInSeconds: Long? = null,
)

@Singleton
class RemoteTokenRefresher
    @Inject
    constructor(
        private val api: TokenApi,
        private val errorMapper: ErrorMapper,
        private val clock: AppClock,
    ) : TokenRefresher {
        override suspend fun refresh(refreshToken: String): SessionToken =
            mappingErrors(errorMapper) {
                val pair = api.refresh(TokenRefreshRequestDto(refreshToken = refreshToken))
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
            /** A server that omits expires_in still issued a working token. */
            const val DEFAULT_LIFETIME_SECONDS = 300L
        }
    }
