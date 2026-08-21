package com.anhvu.loanpay.data.remote

import com.anhvu.loanpay.domain.error.DomainError
import com.anhvu.loanpay.domain.logging.AppLogger
import com.anhvu.loanpay.domain.logging.LogCategory
import com.anhvu.loanpay.domain.repository.SessionStore
import com.anhvu.loanpay.domain.repository.SessionToken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One bounded recovery attempt in front of the session teardown: a 401 tries
 * a token refresh and a replay before the user is sent back through login.
 *
 * WHY: the invariant is N concurrent 401s → 1 refresh, N replays, 0 refresh
 * loops — and the legacy teardown is byte-for-byte the FAILURE case, not a
 * removed behavior. When this class gives up (returns null), the 401
 * propagates through the existing path untouched: ErrorMapper still emits
 * Unauthorized, the logout sweep and re-auth flow run exactly as before.
 *
 * KOTLIN: okhttp3.Authenticator is a SYNCHRONOUS contract invoked on OkHttp's
 * worker thread, while the session store and refresh call suspend — the
 * runBlocking bridge is deliberate and bounded (the client's callTimeout
 * spans authenticate(), and the refresh call has its own client timeouts).
 * An Interceptor was NOT used: Authenticator ships OkHttp's own replay-once
 * machinery — the request is re-sent with headers intact and priorResponse
 * chained, which is exactly the loop guard and byte-identical replay this
 * recovery needs.
 *
 * Single-flight: one Mutex, double-checked token read. Waiters that arrive
 * while a refresh is in flight suspend on the lock, then RE-READ the session
 * token — if it changed since their failing request, someone else already
 * refreshed and they replay with the new token without a second refresh.
 * Only the first caller through the lock performs the exchange.
 */
@Singleton
class TokenRefreshAuthenticator
    @Inject
    constructor(
        private val sessionStore: SessionStore,
        private val tokenRefresher: TokenRefresher,
        private val logger: AppLogger,
    ) : Authenticator {
        private val refreshMutex = Mutex()

        override fun authenticate(
            route: Route?,
            response: Response,
        ): Request? {
            // Give-up rule: this request was already replayed once — a second
            // 401 means the fresh token is ALSO rejected; propagate it.
            if (response.priorResponse != null) return null
            // A request that carried no token cannot be fixed by a new one.
            val failedBearer =
                response.request.header(AUTHORIZATION)?.removePrefix(BEARER_PREFIX) ?: return null
            val replayBearer =
                runBlocking {
                    refreshMutex.withLock {
                        val current = sessionStore.token.first()
                        when {
                            // Logged out (or swept by a failed refresh) meanwhile.
                            current == null -> null
                            // Double-checked read: the token moved while we
                            // waited on the lock — refresh already happened.
                            current.value != failedBearer -> current.value
                            else -> refreshAndStore(current)
                        }
                    }
                } ?: return null
            return response.request
                .newBuilder()
                .header(AUTHORIZATION, BEARER_PREFIX + replayBearer)
                .build()
        }

        private suspend fun refreshAndStore(current: SessionToken): String? {
            val refreshValue = current.refreshValue ?: return null
            return try {
                val fresh = tokenRefresher.refresh(refreshValue)
                sessionStore.save(fresh)
                fresh.value
            } catch (_: DomainError.Unauthorized) {
                // FINTECH: the server REJECTED the refresh token — the pair is
                // dead, and keeping it would re-run this doomed exchange on
                // every request. The existing logout sweep (token + cached
                // PII + outbox) is the one correct answer; the caller's 401
                // then drives the normal re-auth flow.
                logger.warn(LogCategory.NETWORK, "token refresh rejected, ending session")
                sessionStore.clearAll()
                null
            } catch (error: DomainError) {
                // Transient failure (offline, timeout, 5xx): the pair may
                // still be good, so the session survives — this request fails
                // with 401 and a later request retries the refresh.
                logger.warn(
                    LogCategory.NETWORK,
                    "token refresh failed: ${error.javaClass.simpleName}",
                )
                null
            }
        }

        private companion object {
            const val AUTHORIZATION = "Authorization"
            const val BEARER_PREFIX = "Bearer "
        }
    }
