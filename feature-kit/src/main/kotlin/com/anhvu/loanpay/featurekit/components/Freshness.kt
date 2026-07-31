package com.anhvu.loanpay.featurekit.components

/**
 * How fresh the data on screen is. Fresh renders nothing; Stale renders an
 * honest "Updated Xm ago".
 */
sealed interface Freshness {
    data object Fresh : Freshness

    data class Stale(
        val updatedMinutesAgo: Long,
    ) : Freshness
}
