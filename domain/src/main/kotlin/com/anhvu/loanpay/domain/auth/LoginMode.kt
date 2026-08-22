package com.anhvu.loanpay.domain.auth

import kotlinx.coroutines.flow.Flow

/**
 * Which login front door the app presents. STUB is the runtime default
 * (zero-setup demos against the fake backend); OAUTH drives the browser
 * flow against the bundled mock identity provider and is flipped from the
 * debug menu only.
 */
enum class LoginMode {
    STUB,
    OAUTH,
}

interface LoginModeProvider {
    val mode: Flow<LoginMode>

    suspend fun set(mode: LoginMode)
}
