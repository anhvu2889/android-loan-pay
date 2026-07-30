package com.anhvu.loanpay.data.fake

import kotlinx.coroutines.delay
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

/**
 * The fake network. Applies latency and the configured failure mode, then
 * runs the request block.
 *
 * ARCH: failures are thrown as REAL transport exceptions so the fake
 * repositories exercise the same ErrorMapper path as the Retrofit ones. If
 * the fake produced DomainError directly, the mapping layer would be dead
 * code until the first staging build — the worst possible place to discover
 * a mapping bug.
 *
 * KOTLIN: latency uses kotlinx delay(), which cooperates with runTest's
 * virtual time — tests of "slow endpoint" behavior complete in milliseconds
 * of real time. // VS-IOS: same role as Task.sleep under the iOS twin's
 * gated-continuation tests, but virtual time skips the wait entirely.
 */
@Singleton
class FakeGateway
    @Inject
    constructor(
        private val config: FakeBackendConfig,
    ) {
        /** Seeded so "flaky" behaves the same in every demo and test run. */
        var random: Random = Random(seed = 42)

        suspend fun <T> call(
            endpoint: FakeEndpoint,
            block: suspend () -> T,
        ): T {
            delay(config.baseLatencyMillis)
            when (val mode = config.mode(endpoint)) {
                is FailureMode.None -> Unit
                is FailureMode.Fail -> throwTransport(mode.failure)
                is FailureMode.Flaky ->
                    if (random.nextDouble() < mode.failureRate) {
                        throwTransport(mode.failure)
                    }
                is FailureMode.Slow -> delay(mode.extraMillis)
            }
            return block()
        }

        @Suppress("MagicNumber")
        private fun throwTransport(failure: TransportFailure): Nothing =
            when (failure) {
                TransportFailure.OFFLINE -> throw UnknownHostException("fake: no route to host")
                TransportFailure.TIMEOUT -> throw SocketTimeoutException("fake: timed out")
                TransportFailure.SERVER_ERROR -> throw httpException(code = 500)
                TransportFailure.UNAUTHORIZED -> throw httpException(code = 401)
                TransportFailure.NOT_FOUND -> throw httpException(code = 404)
                TransportFailure.MALFORMED -> throw SerializationException("fake: unexpected JSON")
            }

        private fun httpException(code: Int): HttpException =
            HttpException(Response.error<Any>(code, "".toResponseBody()))
    }
