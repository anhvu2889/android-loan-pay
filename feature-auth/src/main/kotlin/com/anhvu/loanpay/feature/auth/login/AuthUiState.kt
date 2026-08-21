package com.anhvu.loanpay.feature.auth.login

import com.anhvu.loanpay.domain.auth.LoginMode
import com.anhvu.loanpay.domain.error.DomainError

/**
 * The login flow: credentials → biometric gate → done. A saved token skips
 * the form and starts at the gate (a fresh process is LOCKED, not logged out).
 */
sealed interface AuthUiState {
    data class LoginForm(
        val username: String = "",
        val password: String = "",
        val submitting: Boolean = false,
        val error: DomainError? = null,
        /** STUB shows the credentials form; OAUTH shows the browser hand-off. */
        val loginMode: LoginMode = LoginMode.STUB,
    ) : AuthUiState {
        val canSubmit: Boolean = username.isNotBlank() && password.isNotBlank() && !submitting
    }

    data class BiometricGate(
        val failureMessage: String? = null,
    ) : AuthUiState

    /** Session unlocked — the shell navigates away; this screen is done. */
    data object Done : AuthUiState
}

sealed interface AuthAction {
    data class UsernameChanged(
        val value: String,
    ) : AuthAction

    data class PasswordChanged(
        val value: String,
    ) : AuthAction

    data object Submit : AuthAction

    /** Opens the mock IdP's /authorize in a Custom Tab (OAuth mode only). */
    data object StartOAuth : AuthAction

    data object BiometricSucceeded : AuthAction

    data class BiometricFailed(
        val message: String,
    ) : AuthAction

    /**
     * No biometric hardware / nothing enrolled. The gate steps aside — the
     * emerging-markets fleet includes devices with no sensor, and locking
     * those users out entirely is worse than credential-only auth.
     */
    data object BiometricUnavailable : AuthAction
}
