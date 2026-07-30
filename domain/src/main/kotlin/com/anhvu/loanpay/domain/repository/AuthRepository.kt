package com.anhvu.loanpay.domain.repository

import java.time.Instant

interface AuthRepository {
    suspend fun login(
        username: String,
        password: String,
    ): SessionToken
}

data class SessionToken(
    val value: String,
    val expiresAt: Instant,
)
