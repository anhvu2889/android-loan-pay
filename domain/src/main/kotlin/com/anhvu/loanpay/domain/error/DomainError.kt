package com.anhvu.loanpay.domain.error

/**
 * The complete error vocabulary above the data layer. ViewModels and UI see
 * DomainError and nothing else — IOException, HttpException and
 * SerializationException die at the data boundary in ErrorMapper.
 *
 * KOTLIN: a sealed class (not enum) because cases carry payload (ServerError's
 * code, InvalidData's keyPath), and (not interface) because all cases share
 * the Exception supertype and the userMessage/isRetryable contract.
 * // VS-IOS: the Swift twin models this as an enum with associated values
 * conforming to Error. Kotlin's sealed hierarchy is the same closed sum type,
 * with exhaustive `when` playing the role of exhaustive `switch`.
 */
sealed class DomainError(
    message: String,
) : Exception(message) {
    /** What the user should read. Never a transport detail, never a stack trace. */
    abstract val userMessage: String

    /**
     * Whether an automatic or user-facing retry is meaningful.
     * FINTECH: retryable describes the TRANSPORT, not the operation — a
     * payment is never auto-retried even on a retryable error, because a
     * timed-out submission may have landed. A human retries with the SAME
     * idempotency key.
     */
    abstract val isRetryable: Boolean

    data object Offline : DomainError("offline") {
        override val userMessage = "You're offline. Check your connection and try again."
        override val isRetryable = true
    }

    data object Timeout : DomainError("timeout") {
        override val userMessage = "The request took too long. Please try again."
        override val isRetryable = true
    }

    data object Unauthorized : DomainError("unauthorized") {
        override val userMessage = "Your session has expired. Please sign in again."
        override val isRetryable = false
    }

    data object NotFound : DomainError("not found") {
        override val userMessage = "We couldn't find what you were looking for."
        override val isRetryable = false
    }

    data class ServerError(
        val code: Int,
    ) : DomainError("server error $code") {
        override val userMessage = "Something went wrong on our side. Please try again."
        override val isRetryable = true
    }

    /**
     * FINTECH: carries the failing key path ONLY — never the raw payload.
     * A malformed loan response contains names, balances and device ids; a
     * key path like "loans[3].outstanding" diagnoses the same bug with zero
     * PII in the log line.
     */
    data class InvalidData(
        val keyPath: String,
    ) : DomainError("invalid data at $keyPath") {
        override val userMessage = "We received unexpected data. Please try again later."
        override val isRetryable = false
    }

    /**
     * FINTECH: a certificate-pin mismatch is indistinguishable from an active
     * man-in-the-middle, so it gets its OWN case — it must never be presented
     * or logged as a generic network hiccup, and it is never retryable.
     */
    data object PinningFailure : DomainError("certificate pinning failure") {
        override val userMessage = "A secure connection could not be established."
        override val isRetryable = false
    }

    data object Unknown : DomainError("unknown") {
        override val userMessage = "Something unexpected happened. Please try again."
        override val isRetryable = false
    }
}
