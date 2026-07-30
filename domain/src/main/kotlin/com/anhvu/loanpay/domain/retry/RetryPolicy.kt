package com.anhvu.loanpay.domain.retry

/**
 * Backoff schedule for automatic retries. The list length IS the retry cap.
 *
 * FINTECH: auto-retry exists for exactly one call in this app — the initial
 * loan-list load, where a retry is free (a read). It must NEVER be applied
 * to payment submission: a timed-out payment may have landed server-side,
 * and only a human decision (with the same idempotency key) retries it.
 */
data class RetryPolicy(
    val backoffMillis: List<Long>,
) {
    companion object {
        /** Two retries: 0.5s then 1s. */
        val initialLoad: RetryPolicy = RetryPolicy(backoffMillis = listOf(500L, 1_000L))
    }
}
