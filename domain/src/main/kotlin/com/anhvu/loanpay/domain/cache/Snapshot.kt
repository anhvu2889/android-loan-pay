package com.anhvu.loanpay.domain.cache

import java.time.Instant

/**
 * A value plus WHERE it came from. The UI renders cached data immediately but
 * must be able to say so — "Updated 4m ago" is honesty, not decoration, in an
 * app about money.
 */
data class Snapshot<T>(
    val value: T,
    val origin: Origin,
)

sealed interface Origin {
    /** Served from the local cache; [storedAt] drives the staleness label. */
    data class Cache(
        val storedAt: Instant,
    ) : Origin

    data object Network : Origin
}
