package com.anhvu.loanpay.featurekit.navigation

/**
 * Holds the ONE destination the user was headed to when auth interrupted
 * them (a deep link into a guarded screen, a session timeout mid-flow).
 *
 * WHY: consume() returns the destination AT MOST ONCE. If it stayed readable,
 * every auth success would re-fire the old deep link — pay-screen links
 * re-opening on every unlock is exactly the bug this store exists to prevent.
 *
 * ARCH: a plain class (no DI annotations) so :feature-kit stays free of the
 * DI runtime; the app module provides it as a singleton.
 */
class PendingDestinationStore {
    private var pending: Any? = null

    fun set(destination: Any) {
        pending = destination
    }

    fun consume(): Any? {
        val destination = pending
        pending = null
        return destination
    }
}
