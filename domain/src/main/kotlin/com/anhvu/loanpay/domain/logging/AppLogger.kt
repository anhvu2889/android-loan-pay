package com.anhvu.loanpay.domain.logging

/**
 * The app-wide logging seam.
 *
 * FINTECH: the no-PII rule. Log lines may carry ids, error TYPES, counts and
 * timings — never names, national ids, phone numbers, token values or amounts.
 * "Payment failed: Timeout (loan 123)" diagnoses everything; "Payment of
 * $412.50 for Nguyen Van A failed" is a data leak with a stack trace.
 */
interface AppLogger {
    fun debug(
        category: LogCategory,
        message: String,
    )

    fun warn(
        category: LogCategory,
        message: String,
    )

    fun error(
        category: LogCategory,
        message: String,
        throwable: Throwable? = null,
    )
}

enum class LogCategory {
    NETWORK,
    PAYMENT,
    OUTBOX,
    UI,
}
