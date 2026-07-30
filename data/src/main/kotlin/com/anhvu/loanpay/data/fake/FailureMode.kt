package com.anhvu.loanpay.data.fake

/**
 * How a fake endpoint should misbehave.
 *
 * KOTLIN: sealed interface, not enum — Flaky and Slow carry configuration.
 * The moment one case needs payload the whole set graduates from enum.
 */
sealed interface FailureMode {
    data object None : FailureMode

    /** Fail every call with the given transport-level failure. */
    data class Fail(
        val failure: TransportFailure,
    ) : FailureMode

    /** Fail a fraction of calls, for exercising retry paths realistically. */
    data class Flaky(
        val failureRate: Double,
        val failure: TransportFailure = TransportFailure.SERVER_ERROR,
    ) : FailureMode

    /** Succeed, but only after an extra delay. */
    data class Slow(
        val extraMillis: Long,
    ) : FailureMode
}

/**
 * The transport-level failures the fake can produce. Each throws the REAL
 * exception type (UnknownHostException, HttpException…), because the fakes
 * route through the same ErrorMapper as the Retrofit implementation — the
 * fake fakes the network, not the error handling.
 */
enum class TransportFailure {
    OFFLINE,
    TIMEOUT,
    SERVER_ERROR,
    UNAUTHORIZED,
    NOT_FOUND,
    MALFORMED,
}
