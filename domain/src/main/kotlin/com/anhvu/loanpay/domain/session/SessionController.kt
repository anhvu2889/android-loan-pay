package com.anhvu.loanpay.domain.session

import kotlinx.coroutines.flow.Flow

/**
 * ARCH: the session as features see it. The implementation (token storage,
 * inactivity clock, unlock flag) lives in :data; features and the app shell
 * observe and command through this seam only.
 */
interface SessionController {
    val state: Flow<SessionState>

    /** Called when the biometric gate (or its documented fallback) passes. */
    fun unlock()

    suspend fun logout()

    fun appBackgrounded()

    suspend fun appForegrounded()
}
