package com.anhvu.loanpay.domain.time

import java.time.Instant

/**
 * WHY: every "now" in the app flows through this seam. Cache freshness
 * ("Updated 4m ago"), retry backoff and inactivity timeout are all
 * time-dependent behaviors that must be testable with a fixed, hand-advanced
 * clock instead of the wall clock.
 */
fun interface AppClock {
    fun now(): Instant
}
