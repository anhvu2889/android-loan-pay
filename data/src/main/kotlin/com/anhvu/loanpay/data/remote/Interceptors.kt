package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.domain.repository.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okhttp3.Interceptor
import okhttp3.Response
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adds `Authorization: Bearer <token>` when a session exists.
 *
 * KOTLIN: interceptors are synchronous, the token store is a Flow — the cache
 * collects the flow on the app scope into a @Volatile field so the hot path
 * never blocks on a coroutine. A logged-out user simply sends no header and
 * the server's 401 flows through the normal SessionExpired machinery.
 */
@Singleton
class AuthInterceptor
    @Inject
    constructor(
        sessionStore: SessionStore,
        appScope: CoroutineScope,
    ) : Interceptor {
        @Volatile
        private var bearer: String? = null

        init {
            appScope.launch {
                sessionStore.token.collect { token -> bearer = token?.value }
            }
        }

        override fun intercept(chain: Interceptor.Chain): Response {
            val token = bearer ?: return chain.proceed(chain.request())
            return chain.proceed(
                chain
                    .request()
                    .newBuilder()
                    .header("Authorization", "Bearer $token")
                    .build(),
            )
        }
    }

/**
 * One X-Correlation-ID per request — the id that lets a support engineer walk
 * a single user action across app logs, gateway logs and backend traces.
 * FINTECH: correlation ids carry no user data; they exist precisely so logs
 * can correlate WITHOUT echoing identity.
 */
@Singleton
class CorrelationIdInterceptor
    @Inject
    constructor() : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response =
            chain.proceed(
                chain
                    .request()
                    .newBuilder()
                    .header("X-Correlation-ID", UUID.randomUUID().toString())
                    .build(),
            )
    }
