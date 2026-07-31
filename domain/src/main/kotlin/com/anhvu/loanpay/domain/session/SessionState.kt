package com.anhvu.loanpay.domain.session

/**
 * The app-level auth state.
 * LOGGED_OUT: no token — full login required.
 * LOCKED: a token exists but this process hasn't passed the biometric gate.
 * ACTIVE: token present and unlocked.
 */
enum class SessionState {
    LOGGED_OUT,
    LOCKED,
    ACTIVE,
}
